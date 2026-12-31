package com.rajiya.ai.data

import java.util.UUID

enum class Sender { USER, AI, SYSTEM }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: Sender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

sealed class ConnectionState {
    data object NotConfigured : ConnectionState()
    data object Testing : ConnectionState()
    data object Connected : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}

sealed class PendingAction(val descriptionBn: String) {
    data class DialNumber(val number: String) :
        PendingAction("ডায়ালার খুলে $number নম্বরটি বসাতে চাও?")

    data class PrepareSms(val number: String, val body: String) :
        PendingAction("SMS অ্যাপে মেসেজটা তৈরি করে রিভিউয়ের জন্য খুলতে চাও?")

    data class SetAlarm(val hour: Int, val minute: Int, val label: String) :
        PendingAction("সকাল/রাত %02d:%02d-এ '%s' অ্যালার্ম সেট করতে চাও?".format(hour, minute, label))
}

data class RajiyaUiState(
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            sender = Sender.AI,
            text = "হ্যালো! আমি রাজিয়া (RAJIYA AI)। বাংলা, ইংরেজি বা বাংলিশে বলো বা লেখো—আমি সাহায্য করতে প্রস্তুত!"
        )
    ),
    val inputText: String = "",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isThinking: Boolean = false,
    val micLevel: Float = 0f,
    val apiKey: String = "",
    val selectedModel: String = "gemini-3.5-flash-lite",
    val connectionState: ConnectionState = ConnectionState.NotConfigured,
    val pendingAction: PendingAction? = null,
    val autoSpeak: Boolean = true,
    val voiceLanguage: String = "bn-BD"
)
