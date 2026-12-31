package com.rajiya.ai.data

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class GeminiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val systemPrompt = """
        You are RAJIYA AI, a warm, polite, Jarvis-style personal Android assistant.
        - Understand Bangla, English, and Banglish naturally.
        - Always reply in the SAME language the user used (natural Bangla if Bangla, etc.).
        - Keep spoken replies crisp (1 to 3 short sentences) unless asked for detail.
        - Never claim you executed a sensitive device action (payment, password, OTP) automatically.
    """.trimIndent()

    suspend fun testConnection(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key খালি আছে।"))
        }
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", "Reply with only: OK")))
            }))
        }
        executeRequest(apiKey, model, body)
    }

    suspend fun sendMessage(
        apiKey: String,
        model: String,
        history: List<ChatMessage>,
        userText: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Settings থেকে আগে তোমার Gemini API key সেভ করো।")
            )
        }

        val contents = JSONArray()
        history.takeLast(12).forEach { msg ->
            if (msg.sender == Sender.USER || msg.sender == Sender.AI) {
                contents.put(JSONObject().apply {
                    put("role", if (msg.sender == Sender.USER) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                })
            }
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userText)))
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 4096)
            })
        }
        executeRequest(apiKey, model, payload)
    }

    suspend fun sendImageMessage(
        apiKey: String,
        model: String,
        bitmap: Bitmap,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Settings থেকে আগে তোমার Gemini API key সেভ করো।")
            )
        }
        val b64 = encodeBitmap(bitmap)
        val parts = JSONArray()
            .put(JSONObject().put("text", userPrompt))
            .put(JSONObject().put("inlineData", JSONObject().apply {
                put("mimeType", "image/jpeg")
                put("data", b64)
            }))

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.6)
                put("maxOutputTokens", 4096)
            })
        }
        executeRequest(apiKey, model, payload)
    }

    private fun encodeBitmap(src: Bitmap): String {
        val maxSide = 768
        val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height).coerceAtLeast(1))
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * scale).toInt().coerceAtLeast(1),
                (src.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else src
        val out = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 78, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun executeRequest(apiKey: String, model: String, payload: JSONObject): Result<String> {
        return try {
            val cleanModel = model.ifBlank { SecureKeyStore.DEFAULT_MODEL }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonType))
                .build()

            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = when (resp.code) {
                        400 -> "ভুল API key বা মডেল নাম ($cleanModel)।"
                        403 -> "এই API key-এর অনুমতি নেই।"
                        429 -> "ফ্রি কোটা সাময়িক শেষ হয়েছে—একটু পরে আবার চেষ্টা করো।"
                        else -> "সার্ভার ত্রুটি (${resp.code})"
                    }
                    return Result.failure(RuntimeException(errMsg))
                }
                val root = JSONObject(raw)
                val candidates = root.optJSONArray("candidates")
                val text = candidates
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                    .trim()

                if (text.isBlank()) {
                    Result.failure(RuntimeException("ফাঁকা উত্তর এসেছে, আবার চেষ্টা করো।"))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("ইন্টারনেট সংযোগ চেক করো: ${e.localizedMessage ?: "অজানা ত্রুটি"}"))
        }
    }
}
