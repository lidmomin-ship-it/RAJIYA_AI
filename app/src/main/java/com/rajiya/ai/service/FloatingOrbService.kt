package com.rajiya.ai.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import com.rajiya.ai.MainActivity
import com.rajiya.ai.R
import com.rajiya.ai.agent.ActionExecutor
import com.rajiya.ai.agent.CommandParser
import com.rajiya.ai.agent.ParsedCommand
import com.rajiya.ai.agent.RajiyaAccessibilityService
import com.rajiya.ai.agent.ScreenAgentEngine
import com.rajiya.ai.agent.StudioPipeline
import com.rajiya.ai.data.GeminiClient
import com.rajiya.ai.data.SecureKeyStore
import com.rajiya.ai.voice.VoiceInputManager
import com.rajiya.ai.voice.VoiceOutputManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOrbService : Service() {

    companion object {
        const val ACTION_STOP = "com.rajiya.ai.STOP_FLOATING_ORB"
        const val EXTRA_START_VOICE = "extra_start_voice"
        private const val CHANNEL_ID = "rajiya_floating_orb"
        private const val NOTIF_ID = 4201

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private var windowManager: WindowManager? = null
    private var bubbleView: FrameLayout? = null
    private var ringDrawable: GradientDrawable? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var keyStore: SecureKeyStore
    private lateinit var gemini: GeminiClient
    private lateinit var screenAgent: ScreenAgentEngine
    private lateinit var studioPipeline: StudioPipeline
    private lateinit var executor: ActionExecutor
    private lateinit var voiceOut: VoiceOutputManager
    private lateinit var voiceIn: VoiceInputManager

    @Volatile private var continuousMode = false
    @Volatile private var isListening = false
    @Volatile private var isSpeaking = false
    @Volatile private var isThinking = false
    @Volatile private var activeVoiceAgent: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        keyStore = SecureKeyStore(this)
        gemini = GeminiClient()
        screenAgent = ScreenAgentEngine(gemini)
        studioPipeline = StudioPipeline(gemini)
        executor = ActionExecutor(this)

        voiceOut = VoiceOutputManager(this) { speaking ->
            isSpeaking = speaking
            updateBubbleColor()
            if (!speaking) {
                if (continuousMode) scheduleNextListen(900L)
                updateBubbleColor()
            }
        }

        voiceIn = VoiceInputManager(
            context = this,
            onReady = {
                isListening = true
                updateBubbleColor()
            },
            onLevelChanged = {},
            onResult = { text ->
                isListening = false
                mainHandler.post { android.widget.Toast.makeText(this@FloatingOrbService, "শুনলাম: $text", android.widget.Toast.LENGTH_SHORT).show() }; handleBubbleVoiceInput(text)
            },
            onError = { msg, retryable -> mainHandler.post { android.widget.Toast.makeText(this@FloatingOrbService, "মাইক: $msg", android.widget.Toast.LENGTH_SHORT).show() }
                isListening = false
                updateBubbleColor()
                if (retryable && continuousMode) scheduleNextListen(900L) else continuousMode = false
                updateBubbleColor()
            },
            onStopped = {
                isListening = false
                updateBubbleColor()
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
        if (bubbleView == null) showBubble()
        isRunning = true
        return START_STICKY
    }

    private fun updateBubbleColor() {
        mainHandler.post {
            val hex = when {
                isListening -> "#FF4D6A" // Red while listening
                isThinking -> "#4D8BFF"  // Blue while thinking/reading screen
                isSpeaking -> "#4FFFC8"  // Mint while speaking
                continuousMode -> "#00E5FF"
                else -> "#00B8D4"        // Calm cyan when idle
            }
            ringDrawable?.setColor(Color.parseColor(hex))
        }
    }

    private fun scheduleNextListen(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (continuousMode && !isListening && !isSpeaking && !isThinking) {
                voiceIn.startListening("bn-BD")
            }
        }, maxOf(delayMs, 900L))
    }

    private fun toggleBubbleVoice() {
        if (continuousMode || isListening || isSpeaking) {
            // Stop continuous voice cleanly
            continuousMode = false
            isThinking = false
            mainHandler.removeCallbacksAndMessages(null)
            voiceIn.stop()
            voiceOut.stop()
            updateBubbleColor()
        } else {
            // Start continuous voice RIGHT HERE without opening MainActivity!
            continuousMode = true
            updateBubbleColor()
            voiceOut.stop()
            voiceIn.startListening("bn-BD")
        }
    }

    private fun speakFromBubble(text: String) {
        val key = keyStore.getApiKey()
        voiceOut.speak(text, key)
    }

    private fun handleBubbleVoiceInput(text: String) {
        val lowRaw = text.lowercase().trim()
        // Instant voice disconnect / shutdown command (works anytime)
        val asksShutdown = lowRaw.contains("তুমি অফ হও") || lowRaw.contains("অফ হও") ||
            lowRaw.contains("বন্ধ হও") || lowRaw.contains("কেটে যাও") ||
            lowRaw.contains("ডিসকানেক্ট") || lowRaw.contains("বিদায়") ||
            lowRaw == "stop" || lowRaw == "exit" || lowRaw == "close"
        if (asksShutdown) {
            continuousMode = false
            activeVoiceAgent = null
            isListening = false
            isThinking = false
            voiceIn.stop()
            voiceOut.stop()
            stopSelf()
            return
        }
        // Wake-word filter: respond ONLY when user calls "রাজিয়া" (stays quiet otherwise)
        val wakeWords = listOf("রাজিয়া", "রাজিয়া", "রাযিয়া", "রাযিয়া", "রায়িয়া", "rajiya", "raziya", "রাজি", "রোজি", "rosie", "এডিটর", "editor", "গল্পকার", "writer", "অ্যানালিস্ট", "analyst")
        val matchedWake = wakeWords.firstOrNull { lowRaw.contains(it) }
        // Voice Agent Handoff — transfer the call directly to another agent by voice!
        val handoff = when {
            (lowRaw.contains("এডিটর") || lowRaw.contains("editor")) &&
                (lowRaw.contains("দাও") || lowRaw.contains("ডাক") || lowRaw.contains("পাঠা") || lowRaw.contains("কথা বল") || lowRaw.contains("খবর") || lowRaw.contains("কলটা") || lowRaw.contains("আস") || activeVoiceAgent != "editor") -> "editor"
            (lowRaw.contains("গল্পকার") || lowRaw.contains("রাইটার") || lowRaw.contains("writer")) &&
                (lowRaw.contains("দাও") || lowRaw.contains("ডাক") || lowRaw.contains("পাঠা") || lowRaw.contains("কথা বল") || lowRaw.contains("খবর") || lowRaw.contains("কলটা") || lowRaw.contains("আস") || activeVoiceAgent != "writer") -> "writer"
            (lowRaw.contains("অ্যানালিস্ট") || lowRaw.contains("analyst") || (lowRaw.contains("ইউটিউব") && (lowRaw.contains("দাও") || lowRaw.contains("ডাক") || lowRaw.contains("খবর") || lowRaw.contains("এজেন্ট")))) -> "youtube"
            (lowRaw.contains("রোজি") || lowRaw.contains("rosie")) &&
                (lowRaw.contains("দাও") || lowRaw.contains("ডাক") || lowRaw.contains("পাঠা") || lowRaw.contains("কথা বল") || lowRaw.contains("খবর") || lowRaw.contains("কলটা") || lowRaw.contains("আস") || activeVoiceAgent != "rosie") -> "rosie"
            (lowRaw.contains("রাজি") || lowRaw.contains("rajiya")) && (lowRaw.contains("দাও") || lowRaw.contains("ডাক") || lowRaw.contains("ফিরে")) -> "rajiya"
            else -> null
        }
        if (handoff != null) {
            if (handoff == "rajiya") {
                activeVoiceAgent = null
                speakFromBubble("হ্যাঁ স্যার, আমি রাজিয়া ফিরে এসেছি! বলুন কী করতে হবে?")
                return
            }
            activeVoiceAgent = handoff
            val greeting = when (handoff) {
                "youtube" -> "হ্যাঁ স্যার, আমি ইউটিউব অ্যানালিস্ট এসেছি! কী বিশ্লেষণ করতে হবে বলুন?"
                "writer" -> "হ্যাঁ স্যার, আমি গল্পকার এসেছি! কী গল্প বা নাটক লিখবো বলুন?"
                "editor" -> "হ্যাঁ স্যার, আমি এডিটর এসেছি! কী এডিট বা টাইটেল সাজাতে হবে বলুন?"
                "rosie" -> "হ্যাঁ স্যার, আমি রোজি এসেছি! কোন ভিডিও আপলোড করতে হবে বলুন?"
                else -> "হ্যাঁ স্যার, এসেছি!"
            }
            speakFromBubble(greeting)
            return
        }

        if (false && matchedWake == null && activeVoiceAgent == null) {
            return
        }
        val cleanedText = if (matchedWake != null) text.replace(Regex(matchedWake, RegexOption.IGNORE_CASE), "").trim().ifBlank { text } else text.trim()
        val low = cleanedText.lowercase().trim()
        if (low == "থামো" || low == "চুপ করো" || low == "stop" || low == "বন্ধ করো") {
            continuousMode = false
            updateBubbleColor()
            speakFromBubble("ঠিক আছে, থেমে গেলাম।")
            return
        }

        // Screen-reading & Accessibility commands (reads the actual app BEHIND the bubble!)
        val asksScreen = low.contains("স্ক্রিন") || low.contains("স্কিন") || low.contains("স্ক্যান") || low.contains("screen") ||
            low.contains("কী দেখা") || low.contains("কি দেখা") || low.contains("কী আছে") ||
            low.contains("কি আছে") || low.contains("পড়ে দাও") || low.contains("পড়ে দাও") ||
            low.contains("এটা কী") || low.contains("এটা কি") || low.contains("দেখ") || low.contains("ডিসপ্লে") || low.contains("display") || low.contains("পড়") || low.contains("পড়") || low.contains("লেখা") || low.contains("মেসেজ") || low.contains("সামনে") || low.contains("ভুল") || low.contains("সাজেশন") || low.contains("টিপস") || low.contains("পরামর্শ") || low.contains("চেক") || low.contains("থাম্বনেইল") || low.contains("টাইটেল") || low.contains("চ্যানেল") || low.contains("ভাইরাল") || low.contains("viral") || low.contains("ট্রেন্ড") || low.contains("trend") || low.contains("নাটক") || low.contains("এনালাইস") || low.contains("অ্যানালাইজ") || low.contains("সোশ্যাল") || low.contains("ম্যানেজার") || low.contains("পোস্ট") || low.contains("কমেন্ট") || low.contains("হ্যাশট্যাগ") || low.contains("অডিয়েন্স") || low.contains("ভিউ") || low.contains("গ্রো")
        val asksBack = low.contains("ব্যাক") || low.contains("পিছনে") || low.contains("ফিরে যাও") || low == "back"
        val asksHome = low.contains("হোম") || low.contains("go home") || low.contains("home page")
        val asksDown = !low.contains("উপরে") && (low.contains("স্ক্রল") || low.contains("স্কুল") || low.contains("স্কোল") || low.contains("মিসকল") || low.contains("নিচে যা") || low.contains("scroll"))
        val asksUp = low.contains("উপরে") && (low.contains("স্ক্রল") || low.contains("স্কুল") || low.contains("স্কোল") || low.contains("মিসকল") || low.contains("যা") || low.contains("up"))
        val asksClick = low.startsWith("ক্লিক ") || low.startsWith("ট্যাপ ") || low.startsWith("click ")

        if (asksBack || asksHome || asksDown || asksUp || asksClick || (asksScreen && !screenAgent.isActionRequest(cleanedText))) {
            val acc = RajiyaAccessibilityService.instance
            if (acc == null) {
                speakFromBubble("আগে সেটিংসে গিয়ে রাজিয়া এআই স্ক্রিন অ্যাসিস্ট্যান্ট চালু করে দাও।")
                return
            }
            if (acc.isBlockedApp()) {
                speakFromBubble("নিরাপত্তার জন্য ব্যাংকিং, পেমেন্ট বা পাসওয়ার্ড স্ক্রিনে আমি কাজ করি না।")
                return
            }
            when {
                asksBack -> { acc.goBack(); speakFromBubble("পিছনে যাচ্ছি।"); return }
                asksHome -> { acc.goHome(); speakFromBubble("হোম স্ক্রিনে যাচ্ছি।"); return }
                asksDown -> { acc.scrollForward(); speakFromBubble("নিচে স্ক্রল করছি।"); return }
                asksUp -> { acc.scrollBackward(); speakFromBubble("উপরে স্ক্রল করছি।"); return }
                asksClick -> {
                    val target = text.substringAfter(" ").trim()
                    val ok = acc.clickByText(target)
                    speakFromBubble(if (ok) "$target-এ ট্যাপ করেছি।" else "$target বাটনটি পাইনি।")
                    return
                }
                asksScreen -> {
                    isThinking = true
                    updateBubbleColor()
                    val screenText = acc.readVisibleScreenText()
                    val key = keyStore.getApiKey()
                    val model = keyStore.getModel()
                    acc.captureScreenshot { bmp ->
                        serviceScope.launch {
                            val res = if (bmp != null) {
                                gemini.sendImageMessage(
                                    key, model, bmp,
                                    "এই ফোনের স্ক্রিনশটে কী আছে সম্পূর্ণ স্পষ্ট বাংলায় পড়ে শোনাও ও কোনো ভুল থাকলে তার সাজেশন দাও এবং ইউটিউব স্ক্রিন হলে কোন ভিডিও বা কোন ধরনের নাটক/কনটেন্ট ভাইরাল যাচ্ছে তার বিশ্লেষণ ও পরামর্শ দাও, কোনো লাইন বাদ দেবে না। প্রশ্ন: $text"
                                )
                            } else {
                                gemini.sendMessage(
                                    key, model, emptyList(),
                                    "স্ক্রিনের লেখা: $screenText\nপ্রশ্ন: $text (কোনো লাইন বাদ না দিয়ে সম্পূর্ণ লেখা স্পষ্ট বাংলায় পড়ে শোনাও এবং প্রয়োজন হলে সাজেশন দাও)"
                                )
                            }
                            isThinking = false
                            updateBubbleColor()
                            res.fold(
                                onSuccess = { speakFromBubble(it) },
                                onFailure = { speakFromBubble("স্ক্রিনটা এখন পড়তে পারিনি, আবার চেষ্টা করো।") }
                            )
                        }
                    }
                    return
                }
            }
        }

        // Local Android intent commands (open app, alarm, YouTube, etc.)
        val parsed = CommandParser.parse(cleanedText)
        if (parsed !is ParsedCommand.AskGemini) {
            when (val res = executor.execute(parsed)) {
                is ActionExecutor.ExecResult.Done -> speakFromBubble(res.replyBn)
                is ActionExecutor.ExecResult.Unsupported -> speakFromBubble(res.replyBn)
                is ActionExecutor.ExecResult.NeedsConfirmation -> {
                    speakFromBubble("এই কাজের জন্য মূল অ্যাপ খুলে নিশ্চিত করো।")
                }
            }
            return
        }

        // 4-Agent Content Studio Pipeline (Analyst -> Story Writer -> Editor -> Rosie Uploader)
        if (studioPipeline.isStudioRequest(cleanedText)) {
            val key = keyStore.getApiKey()
            val model = keyStore.getModel()
            val screenCtx = RajiyaAccessibilityService.instance?.readVisibleScreenText().orEmpty()
            isThinking = true
            updateBubbleColor()
            speakFromBubble("চার এজেন্ট স্টুডিও চালু করছি—অ্যানালিস্ট, গল্পকার, এডিটর ও রোজি কাজ শুরু করেছে।")
            serviceScope.launch {
                val result = studioPipeline.runPipeline(key, model, cleanedText, screenCtx)
                isThinking = false
                updateBubbleColor()
                speakFromBubble(result)
            }
            return
        }

        // Multi-step AI Accessibility Agent (tap/type/scroll/play/search inside any non-sensitive app!)
        if (screenAgent.isActionRequest(cleanedText)) {
            val key = keyStore.getApiKey()
            val model = keyStore.getModel()
            isThinking = true
            updateBubbleColor()
            serviceScope.launch {
                val reply = screenAgent.runGoal(key, model, cleanedText, maxSteps = 12)
                isThinking = false
                updateBubbleColor()
                speakFromBubble(reply)
            }
            return
        }

        // Normal Gemini conversation right over the current app!
        val key = keyStore.getApiKey()
        val model = keyStore.getModel()
        isThinking = true
        updateBubbleColor()
        serviceScope.launch {
            val res = gemini.sendMessage(key, model, emptyList(), text)
            isThinking = false
            updateBubbleColor()
            res.fold(
                onSuccess = { speakFromBubble(it) },
                onFailure = { speakFromBubble(it.message ?: "উত্তর আনতে সমস্যা হয়েছে।") }
            )
        }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "RAJIYA AI ভাসমান বাবল",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingOrbService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("RAJIYA AI ভাসমান বাবল চালু")
            .setContentText("গোল ছবিতে ট্যাপ করলে অ্যাপ না খুলেই কথা শুনবে")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, "বন্ধ করো", stopIntent).build())
            .setOngoing(true)
            .build()
    }

    private fun showBubble() {
        val density = resources.displayMetrics.density
        val sizePx = (66 * density).toInt()
        val padPx = (4 * density).toInt()

        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#00B8D4"))
        }
        ringDrawable = ring

        val container = FrameLayout(this).apply {
            background = ring
            setPadding(padPx, padPx, padPx, padPx)
            elevation = 10 * density
        }

        val avatar = ImageView(this).apply {
            setImageResource(R.drawable.rajiya_avatar)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        container.addView(avatar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        // Stay right on top of the current app & listen continuously!
                        toggleBubbleVoice()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        bubbleView = container
        windowManager?.addView(container, params)
    }

    override fun onDestroy() {
        isRunning = false
        continuousMode = false
        mainHandler.removeCallbacksAndMessages(null)
        voiceIn.stop()
        voiceOut.shutdown()
        serviceScope.cancel()
        bubbleView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {}
        }
        bubbleView = null
        super.onDestroy()
    }
}
