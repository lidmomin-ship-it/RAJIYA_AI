package com.rajiya.ai.agent

import com.rajiya.ai.data.GeminiClient
import kotlinx.coroutines.delay
import org.json.JSONObject

class ScreenAgentEngine(private val gemini: GeminiClient) {

    fun isActionRequest(text: String): Boolean {
        val low = text.lowercase()
        val keywords = listOf(
            "চাপ দাও", "চাপো", "ক্লিক", "ট্যাপ", "click", "tap", "press",
            "লিখে দাও", "লিখে", "লিখ", "লেখো", "টাইপ", "type", "পাঠাও", "পাঠিয়ে", "পাঠিয়ে", "মেসেজ দাও", "মেসেজ করো", "সেন্ড", "send", "কল দাও", "কল দেও", "কল করো", "ফোন দাও", "ফোন দেও", "ফোন করো", "ডায়াল", "সার্চ", "search",
            "স্ক্রল", "scroll", "চালাও", "play", "বন্ধ করো", "খুলে দাও"
        )
        return keywords.any { low.contains(it) }
    }

    suspend fun runGoal(
        apiKey: String,
        model: String,
        userGoal: String,
        maxSteps: Int = 12
    ): String {
        val acc = RajiyaAccessibilityService.instance
            ?: return "আগে সেটিংসে গিয়ে রাজিয়া এআই স্ক্রিন অ্যাসিস্ট্যান্ট চালু করো।"

        if (acc.isBlockedApp()) {
            return "নিরাপত্তার জন্য ব্যাংকিং, পেমেন্ট বা পাসওয়ার্ড অ্যাপে আমি কাজ করি না।"
        }

        val history = StringBuilder()
        for (step in 1..maxSteps) {
            if (acc.isBlockedApp()) {
                return "সংবেদনশীল অ্যাপ শনাক্ত হয়েছে, তাই কাজটি থামানো হলো।"
            }
            val nodes = acc.snapshotInteractiveNodes()
            if (nodes == "BLOCKED_SENSITIVE_APP") {
                return "নিরাপত্তার জন্য ব্যাংকিং, পেমেন্ট বা পাসওয়ার্ড অ্যাপে আমি কাজ করি না।"
            }

            val prompt = buildString {
                appendLine("You control an Android phone screen via Accessibility.")
                appendLine("User goal: $userGoal")
                appendLine("Step: $step/$maxSteps")
                if (history.isNotEmpty()) appendLine("Previous steps: $history")
                appendLine("Visible interactive nodes:")
                appendLine(nodes)
                appendLine()
                appendLine("Respond with ONLY ONE compact JSON object (no markdown, no explanation):")
                appendLine("{\"action\":\"click\",\"id\":NUMBER}")
                appendLine("{\"action\":\"type\",\"id\":NUMBER,\"text\":\"TEXT\"}")
                appendLine("{\"action\":\"scroll\",\"dir\":\"down\"}")
                appendLine("{\"action\":\"back\"}")
                appendLine("{\"action\":\"home\"}")
                appendLine("{\"action\":\"done\",\"reply\":\"short natural Bangla confirmation\"}")
            }

            val res = gemini.sendMessage(apiKey, model, emptyList(), prompt)
            val raw = res.getOrNull()?.trim().orEmpty()
            val json = parseFirstJson(raw)
                ?: return "স্ক্রিনে ঠিক কোন বাটনে চাপ দিতে হবে বুঝতে পারিনি—আরেকবার পরিষ্কার করে বলো।"

            when (json.optString("action").lowercase()) {
                "click" -> {
                    val id = json.optInt("id", -1)
                    val ok = acc.clickNodeById(id)
                    history.append("step$step:click($id)=$ok; ")
                    delay(1100L)
                }
                "type" -> {
                    val id = json.optInt("id", -1)
                    val txt = json.optString("text")
                    val ok = acc.typeNodeById(id, txt)
                    history.append("step$step:type($id,$txt)=$ok; ")
                    delay(900L)
                }
                "scroll" -> {
                    val dir = json.optString("dir", "down")
                    if (dir == "up") acc.scrollBackward() else acc.scrollForward()
                    history.append("step$step:scroll($dir); ")
                    delay(1000L)
                }
                "back" -> {
                    acc.goBack()
                    history.append("step$step:back; ")
                    delay(900L)
                }
                "home" -> {
                    acc.goHome()
                    history.append("step$step:home; ")
                    delay(900L)
                }
                "done" -> {
                    val reply = json.optString("reply").ifBlank { "কাজটি শেষ করেছি।" }
                    return reply
                }
                else -> return "কাজটি বুঝতে পারিনি, আবার বলো।"
            }
        }
        return "কয়েক ধাপ চেষ্টা করেছি—দেখো তো ঠিক হয়েছে কিনা!"
    }

    private fun parseFirstJson(raw: String): JSONObject? {
        return try {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start >= 0 && end > start) JSONObject(raw.substring(start, end + 1)) else null
        } catch (_: Exception) {
            null
        }
    }
}
