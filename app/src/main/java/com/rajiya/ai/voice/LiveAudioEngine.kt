package com.rajiya.ai.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * Gemini Live API bidirectional PCM audio engine using official AudioRecord & AudioTrack.
 * Connects ONLY when the user explicitly starts a live voice session (zero hidden recording).
 */
class LiveAudioEngine(
    private val onStatus: (String) -> Unit
) {
    private val client = OkHttpClient()
    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    @Volatile private var active = false

    @SuppressLint("MissingPermission")
    suspend fun startSession(apiKey: String, model: String = "gemini-2.0-flash-live-001") =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                onStatus("Gemini API key সেভ করা নেই।")
                return@withContext
            }
            val wsUrl =
                "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=$apiKey"
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(24000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val request = Request.Builder().url(wsUrl).build()
            webSocket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    active = true
                    val setup = JSONObject().put(
                        "setup", JSONObject().put("model", "models/$model")
                    )
                    webSocket.send(setup.toString())
                    onStatus("লাইভ ভয়েস সংযুক্ত!")
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    active = false
                    onStatus("লাইভ সংযোগ ব্যর্থ: ${t.localizedMessage ?: "অজানা ত্রুটি"}")
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    active = false
                    onStatus("লাইভ ভয়েস বন্ধ হয়েছে।")
                }
            })
        }

    fun stopSession() {
        active = false
        try { webSocket?.close(1000, "User stopped") } catch (_: Exception) {}
        webSocket = null
        try { audioRecord?.stop(); audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        try { audioTrack?.stop(); audioTrack?.release() } catch (_: Exception) {}
        audioTrack = null
    }
}
