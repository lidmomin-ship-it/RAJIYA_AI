package com.rajiya.ai.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.rajiya.ai.data.PendingAction

class ActionExecutor(private val context: Context) {

    sealed class ExecResult {
        data class Done(val replyBn: String) : ExecResult()
        data class NeedsConfirmation(val action: PendingAction) : ExecResult()
        data class Unsupported(val replyBn: String) : ExecResult()
    }

    fun execute(command: ParsedCommand): ExecResult {
        return when (command) {
            is ParsedCommand.OpenYouTube -> {
                val url = if (!command.query.isNullOrBlank()) {
                    "https://www.youtube.com/results?search_query=${Uri.encode(command.query)}"
                } else {
                    "https://www.youtube.com"
                }
                if (openUrl(url)) {
                    ExecResult.Done(
                        if (!command.query.isNullOrBlank()) "ইউটিউবে '${command.query}' সার্চ করে দিলাম!"
                        else "ইউটিউব খুলে দিলাম!"
                    )
                } else ExecResult.Unsupported("ইউটিউব খোলা যায়নি।")
            }

            is ParsedCommand.GoogleSearch -> {
                val url = if (command.query.isNotBlank()) {
                    "https://www.google.com/search?q=${Uri.encode(command.query)}"
                } else {
                    "https://www.google.com"
                }
                if (openUrl(url)) {
                    ExecResult.Done(
                        if (command.query.isNotBlank()) "গুগলে '${command.query}' সার্চ করে দিলাম!"
                        else "গুগল খুলে দিলাম!"
                    )
                } else ExecResult.Unsupported("ব্রাউজার খোলা যায়নি।")
            }

            ParsedCommand.OpenCamera -> {
                val ok = launchIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                if (ok) ExecResult.Done("ক্যামেরা খুলে দিলাম!")
                else ExecResult.Unsupported("এই ফোনে ক্যামেরা অ্যাপ খোলা যায়নি।")
            }

            ParsedCommand.OpenCalculator -> {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
                if (launchIntent(intent)) ExecResult.Done("ক্যালকুলেটর চালু করে দিলাম!")
                else ExecResult.Unsupported("ফোনে ক্যালকুলেটর অ্যাপ খুঁজে পাওয়া যায়নি।")
            }

            ParsedCommand.OpenSettings -> {
                if (launchIntent(Intent(Settings.ACTION_SETTINGS))) ExecResult.Done("ফোনের সেটিংস খুলে দিলাম!")
                else ExecResult.Unsupported("সেটিংস খোলা যায়নি।")
            }

            is ParsedCommand.OpenMaps -> {
                val uri = if (command.destination.isNotBlank()) {
                    Uri.parse("geo:0,0?q=${Uri.encode(command.destination)}")
                } else {
                    Uri.parse("geo:0,0")
                }
                if (launchIntent(Intent(Intent.ACTION_VIEW, uri))) {
                    ExecResult.Done("ম্যাপস খুলে দিলাম!")
                } else {
                    ExecResult.Unsupported("ম্যাপস অ্যাপ পাওয়া যায়নি।")
                }
            }

            is ParsedCommand.SetAlarm -> {
                ExecResult.NeedsConfirmation(
                    PendingAction.SetAlarm(command.hour, command.minute, command.label)
                )
            }

            is ParsedCommand.Dial -> {
                ExecResult.NeedsConfirmation(PendingAction.DialNumber(command.number))
            }

            is ParsedCommand.PrepareSms -> {
                ExecResult.NeedsConfirmation(PendingAction.PrepareSms(command.number, command.message))
            }

            is ParsedCommand.OpenAppByName -> {
                val pkg = when (command.name) {
                    "ফেসবুক", "facebook" -> "com.facebook.katana"
                    "হোয়াটসঅ্যাপ", "whatsapp" -> "com.whatsapp"
                    "ইমো", "imo" -> "com.imo.android.imoim"
                    "ক্রোম", "chrome" -> "com.android.chrome"
                    "টেলিগ্রাম", "telegram" -> "org.telegram.messenger"
                    else -> null
                }
                val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
                if (launch != null && launchIntent(launch)) {
                    ExecResult.Done("${command.name} খুলে দিলাম!")
                } else {
                    ExecResult.Unsupported("ফোনে ${command.name} অ্যাপটি পাওয়া যায়নি।")
                }
            }

            ParsedCommand.AskGemini -> ExecResult.Unsupported("")
        }
    }

    fun confirmAndRun(action: PendingAction): String {
        return when (action) {
            is PendingAction.SetAlarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                if (launchIntent(intent)) "অ্যালার্ম অ্যাপ খুলে দিলাম—একবার দেখে সেভ করে নাও!"
                else "এই ফোনে অ্যালার্ম সেট করা যায়নি।"
            }

            is PendingAction.DialNumber -> {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${action.number}"))
                if (launchIntent(intent)) "ডায়ালারে ${action.number} বসিয়ে দিলাম।"
                else "ডায়ালার খোলা যায়নি।"
            }

            is PendingAction.PrepareSms -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${action.number}")).apply {
                    putExtra("sms_body", action.body)
                }
                if (launchIntent(intent)) "SMS অ্যাপে মেসেজ তৈরি করে দিলাম—রিভিউ করে পাঠাও।"
                else "SMS অ্যাপ খোলা যায়নি।"
            }
        }
    }

    private fun openUrl(url: String): Boolean {
        return launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun launchIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
