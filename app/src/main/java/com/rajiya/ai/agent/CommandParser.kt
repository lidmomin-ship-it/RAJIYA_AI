package com.rajiya.ai.agent

sealed class ParsedCommand {
    data class OpenYouTube(val query: String?) : ParsedCommand()
    data class GoogleSearch(val query: String) : ParsedCommand()
    data object OpenSettings : ParsedCommand()
    data object OpenCamera : ParsedCommand()
    data object OpenCalculator : ParsedCommand()
    data class OpenMaps(val destination: String) : ParsedCommand()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : ParsedCommand()
    data class Dial(val number: String) : ParsedCommand()
    data class PrepareSms(val number: String, val message: String) : ParsedCommand()
    data class OpenAppByName(val name: String) : ParsedCommand()
    data object AskGemini : ParsedCommand()
}

object CommandParser {

    fun parse(raw: String): ParsedCommand {
        val t = raw.trim()
        val low = t.lowercase()

        // YouTube — only search when explicitly asked to search/play; otherwise just open YouTube!
        if ((low.contains("ইউটিউব") || low.contains("youtube")) && !low.contains("এজেন্ট") && !low.contains("agent") && !low.contains("অ্যানালিস্ট") && !low.contains("কল")) {
            val wantsSearch = low.contains("সার্চ") || low.contains("search") || low.contains("খোঁজো") ||
                low.contains("খুঁজ") || low.contains("বাজাও") || low.contains("চালাও") || low.contains("play")
            val query = if (wantsSearch) {
                t.replace(Regex("(?i)(ইউটিউবে|ইউটিউব|youtube|ওপেন করো|ওপেন কর|খোলো|ঢোকো|ঢোকা|যাও|প্রবেশ করো|সার্চ করো|সার্চ কর|সার্চ|খোঁজো|খুঁজো|search|open|play|চালু করো|চালু কর|বাজাও|চালাও)"), "")
                    .trim()
                    .ifBlank { null }
            } else {
                null
            }
            return ParsedCommand.OpenYouTube(query)
        }

        // Google Search
        if (low.contains("গুগল") || low.contains("google")) {
            val query = t
                .replace(Regex("(?i)(গুগলে|গুগল|google|আমার জন্য|সার্চ করো|খোঁজো|search|for me|open|ওপেন করো|খোলো)"), "")
                .trim()
            return ParsedCommand.GoogleSearch(query)
        }

        // Camera
        if (low.contains("ক্যামেরা") || low.contains("camera")) {
            return ParsedCommand.OpenCamera
        }

        // Calculator
        if (low.contains("ক্যালকুলেটর") || low.contains("calculator")) {
            return ParsedCommand.OpenCalculator
        }

        // Settings
        if (low.contains("সেটিংস") || low.contains("সেটিং") || low.contains("settings")) {
            return ParsedCommand.OpenSettings
        }

        // Maps
        if (low.contains("ম্যাপ") || low.contains("maps") || low.contains("রাস্তা")) {
            val dest = t
                .replace(Regex("(?i)(ম্যাপসে|ম্যাপে|ম্যাপ|maps|খোলো|যাওয়ার রাস্তা|open|directions to)"), "")
                .trim()
            return ParsedCommand.OpenMaps(dest)
        }

        // Alarm (Bangla & English basic time extraction)
        if (low.contains("অ্যালার্ম") || low.contains("alarm")) {
            val (hour, minute) = extractTime(low)
            return ParsedCommand.SetAlarm(hour, minute, "RAJIYA Alarm")
        }

        // Phone dialer (opens dialer only — never places call silently)
        if (low.contains("কল") || low.contains("call") || low.contains("ডায়াল")) {
            val digits = Regex("[+0-9০-৯]{6,}").find(t)?.value?.let { banglaToAsciiDigits(it) }
            if (!digits.isNullOrBlank()) return ParsedCommand.Dial(digits)
        }

        // SMS draft (opens SMS app for review — never sends silently)
        if (low.contains("এসএমএস") || low.contains("sms") || low.contains("মেসেজ পাঠাও")) {
            val digits = Regex("[+0-9০-৯]{6,}").find(t)?.value?.let { banglaToAsciiDigits(it) }.orEmpty()
            return ParsedCommand.PrepareSms(digits, t)
        }

        // Common apps shortcut
        val appKeywords = listOf("ফেসবুক", "facebook", "হোয়াটসঅ্যাপ", "whatsapp", "ইমো", "imo", "ক্রোম", "chrome", "টেলিগ্রাম", "telegram")
        for (kw in appKeywords) {
            if (low.contains(kw)) return ParsedCommand.OpenAppByName(kw)
        }

        return ParsedCommand.AskGemini
    }

    private fun extractTime(text: String): Pair<Int, Int> {
        val ascii = banglaToAsciiDigits(text)
        val numMatch = Regex("([0-9]{1,2})(?::([0-9]{2}))?").find(ascii)
        var hour = numMatch?.groupValues?.get(1)?.toIntOrNull()
        val minute = numMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0

        if (hour == null) {
            hour = when {
                text.contains("সাত") || text.contains("seven") -> 7
                text.contains("ছয়") || text.contains("six") -> 6
                text.contains("আট") || text.contains("eight") -> 8
                text.contains("পাঁচ") || text.contains("five") -> 5
                text.contains("নয়") || text.contains("nine") -> 9
                else -> 7
            }
        }
        if ((text.contains("রাত") || text.contains("সন্ধ্যা") || text.contains("বিকাল") || text.contains("pm")) && hour < 12) {
            hour += 12
        }
        return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
    }

    private fun banglaToAsciiDigits(input: String): String {
        val bn = "০১২৩৪৫৬৭৮৯"
        val sb = StringBuilder()
        for (ch in input) {
            val idx = bn.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else ch)
        }
        return sb.toString()
    }
}
