package com.rajiya.ai.agent

import com.rajiya.ai.data.GeminiClient

/**
 * 4-Agent Content Studio Pipeline:
 * 1. Analyst  -> Analyzes YouTube/trends & picks a viral topic/natok idea
 * 2. Writer   -> Writes a complete engaging Bengali story/script with dialogue
 * 3. Editor   -> Polishes script, adds strong hook, SEO title, description, hashtags & thumbnail idea
 * 4. Rosie    -> Prepares final upload package (YouTube = Unlisted; Facebook/PipraTube = Public)
 */
class StudioPipeline(private val gemini: GeminiClient) {

    fun isStudioRequest(text: String): Boolean {
        val low = text.lowercase()
        val keywords = listOf(
            "৪ এজেন্ট", "চার এজেন্ট", "4 agent", "স্টুডিও", "studio",
            "গল্প বানাও", "গল্প তৈরি", "নাটক বানাও", "নাটক তৈরি",
            "স্ক্রিপ্ট বানাও", "স্ক্রিপ্ট তৈরি", "পাইপলাইন", "রোজি"
        )
        return keywords.any { low.contains(it) }
    }

    suspend fun runPipeline(
        apiKey: String,
        model: String,
        userTopic: String,
        screenContext: String = ""
    ): String {
        val ctx = if (screenContext.isNotBlank() && screenContext != "BLOCKED_SENSITIVE_APP") {
            "\nবর্তমান ইউটিউব স্ক্রিনের তথ্য: $screenContext"
        } else ""

        // Agent 1: YouTube Analyst
        val analystPrompt = """
            তুমি 'এজেন্ট ১: ইউটিউব অ্যানালিস্ট'।
            ব্যবহারকারীর নির্দেশনা: $userTopic$ctx
            বাংলায় কোন ধরনের ভিডিও বা নাটক এখন ভাইরাল হওয়ার সম্ভাবনা সবচেয়ে বেশি তা বিশ্লেষণ করে ১টি শক্তিশালী ট্রেন্ডিং টপিক, টার্গেট দর্শক এবং মূল হুক নির্বাচন করো। সংক্ষিপ্ত ও স্পষ্ট বাংলায় লেখো।
        """.trimIndent()
        val analystOut = gemini.sendMessage(apiKey, model, emptyList(), analystPrompt)
            .getOrNull()?.trim().orEmpty()
        if (analystOut.isBlank()) return "অ্যানালিস্ট এজেন্ট এখন কাজ করতে পারেনি, আবার চেষ্টা করো।"

        // Agent 2: Story Writer
        val writerPrompt = """
            তুমি 'এজেন্ট ২: গল্পকার (Story Writer)'।
            অ্যানালিস্টের দেওয়া টপিক ও নির্দেশনা:
            $analystOut

            এই টপিকের ওপর ভিত্তি করে একটি আকর্ষণীয়, আবেগঘন ও ভাইরাল-উপযোগী সম্পূর্ণ বাংলা গল্প বা নাটকের স্ক্রিপ্ট লেখো (শুরু হুক, চরিত্র, সংলাপ ও শেষ টুইস্টসহ)।
        """.trimIndent()
        val writerOut = gemini.sendMessage(apiKey, model, emptyList(), writerPrompt)
            .getOrNull()?.trim().orEmpty()
        if (writerOut.isBlank()) return "গল্পকার এজেন্ট এখন লিখতে পারেনি, আবার চেষ্টা করো।"

        // Agent 3: Editor
        val editorPrompt = """
            তুমি 'এজেন্ট ৩: এডিটর (Editor)'।
            গল্পকারের স্ক্রিপ্ট:
            $writerOut

            এটিকে এডিট ও পলিশ করো এবং নিচের ফরম্যাটে রোজির (আপলোডার) জন্য ফাইনাল প্যাকেজ তৈরি করো:
            ১) আকর্ষণীয় ইউটিউব/ফেসবুক টাইটেল
            ২) সম্পূর্ণ ডেসক্রিপশন ও ট্রেন্ডিং হ্যাশট্যাগ
            ৩) থাম্বনেইলের ধারণা
            ৪) পলিশ করা ফাইনাল স্ক্রিপ্ট (কোনো ভুল ছাড়া)
        """.trimIndent()
        val editorOut = gemini.sendMessage(apiKey, model, emptyList(), editorPrompt)
            .getOrNull()?.trim().orEmpty()
        if (editorOut.isBlank()) return "এডিটর এজেন্ট এখন এডিট করতে পারেনি, আবার চেষ্টা করো।"

        // Agent 4: Rosie (Uploader Coordinator)
        return buildString {
            appendLine("✅ ৪-এজেন্ট স্টুডিও কাজ শেষ!")
            appendLine("১) অ্যানালিস্টের টপিক তৈরি হয়েছে।")
            appendLine("২) গল্পকার সম্পূর্ণ গল্প লিখেছে।")
            appendLine("৩) এডিটর টাইটেল, ডেসক্রিপশন ও হ্যাশট্যাগসহ পলিশ করেছে।")
            appendLine("৪) রোজি (আপলোডার) প্রস্তুত — YouTube-এ Unlisted এবং Facebook/PipraTube-এ Public হিসেবে আপলোড করতে ভিডিও সিলেক্ট করে বলো: 'রোজি, আপলোড করো'।")
            appendLine()
            appendLine(editorOut)
        }.trim()
    }
}
