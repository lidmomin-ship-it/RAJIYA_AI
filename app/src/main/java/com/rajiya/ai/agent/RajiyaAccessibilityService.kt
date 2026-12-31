package com.rajiya.ai.agent

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.Executors

class RajiyaAccessibilityService : AccessibilityService() {

    data class NodeSnapshot(val id: Int, val summary: String, val node: AccessibilityNodeInfo)

    companion object {
        @Volatile
        var instance: RajiyaAccessibilityService? = null
            private set

        private val BLOCKED_PACKAGES = listOf(
            "bkash", "nagad", "rocket", "upay", "dbbl", "citytouch", "islamicwallet",
            "nexuspay", "banking", "wallet", "paypal", "paytm", "gpay", "googlepay",
            "com.android.settings.password", "authenticator"
        )

        fun isEnabled(): Boolean = instance != null
    }

    @Volatile
    private var lastNodes: List<NodeSnapshot> = emptyList()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand reading only
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        lastNodes = emptyList()
        super.onDestroy()
    }

    fun isBlockedApp(): Boolean {
        val pkg = rootInActiveWindow?.packageName?.toString()?.lowercase().orEmpty()
        return BLOCKED_PACKAGES.any { pkg.contains(it) }
    }

    fun readVisibleScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        if (isBlockedApp()) return "BLOCKED_SENSITIVE_APP"
        val items = mutableListOf<String>()
        collectText(root, items, 0)
        return items.distinct().take(1500).joinToString(" | ")
    }

    fun snapshotInteractiveNodes(): String {
        val root = rootInActiveWindow ?: return "NO_SCREEN"
        if (isBlockedApp()) return "BLOCKED_SENSITIVE_APP"
        val list = mutableListOf<NodeSnapshot>()
        collectInteractive(root, list, 0)
        lastNodes = list
        return if (list.isEmpty()) "EMPTY_SCREEN"
        else list.joinToString("\n") { "[${it.id}] ${it.summary}" }
    }

    private fun collectInteractive(
        node: AccessibilityNodeInfo?,
        out: MutableList<NodeSnapshot>,
        depth: Int
    ) {
        if (node == null || depth > 14 || out.size >= 45) return
        if (node.isPassword) return
        val txt = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = when {
            txt.isNotBlank() -> txt.take(1500)
            desc.isNotBlank() -> desc.take(1500)
            else -> ""
        }
        val clickable = node.isClickable
        val editable = node.isEditable
        if (clickable || editable || (label.isNotBlank() && node.parent?.isClickable == true)) {
            val tags = buildList {
                if (clickable) add("click")
                if (editable) add("input")
                if (node.isScrollable) add("scroll")
            }.joinToString(",")
            if (label.isNotBlank() || editable) {
                val id = out.size + 1
                out.add(NodeSnapshot(id, "\"$label\" ($tags)", node))
            }
        }
        for (i in 0 until node.childCount) {
            collectInteractive(node.getChild(i), out, depth + 1)
        }
    }

    fun clickNodeById(id: Int): Boolean {
        if (isBlockedApp()) return false
        val snap = lastNodes.firstOrNull { it.id == id } ?: return false
        return clickNodeOrParent(snap.node)
    }

    fun typeNodeById(id: Int, text: String): Boolean {
        if (isBlockedApp()) return false
        val snap = lastNodes.firstOrNull { it.id == id } ?: return false
        val node = snap.node
        if (node.isPassword) return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 14 || out.size >= 300) return
        if (node.isPassword) return
        val txt = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        if (!txt.isNullOrBlank() && txt.length <= 3000) out.add(txt)
        else if (!desc.isNullOrBlank() && desc.length <= 3000) out.add(desc)
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out, depth + 1)
        }
    }

    fun clickByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        if (isBlockedApp()) return false
        val low = query.lowercase().trim()
        if (low.isBlank()) return false
        val target = findNode(root, low) ?: return false
        return clickNodeOrParent(target)
    }

    private fun findNode(node: AccessibilityNodeInfo?, lowQuery: String): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val txt = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (txt.contains(lowQuery) || desc.contains(lowQuery)) return node
        for (i in 0 until node.childCount) {
            val found = findNode(node.getChild(i), lowQuery)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        var cur = node
        var steps = 0
        while (cur != null && steps < 6) {
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
            steps++
        }
        return false
    }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (isBlockedApp()) return false
        return scrollNode(root, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    fun scrollBackward(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (isBlockedApp()) return false
        return scrollNode(root, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    private fun scrollNode(node: AccessibilityNodeInfo?, action: Int): Boolean {
        if (node == null) return false
        if (node.isScrollable && node.performAction(action)) return true
        for (i in 0 until node.childCount) {
            if (scrollNode(node.getChild(i), action)) return true
        }
        return false
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun captureScreenshot(onDone: (Bitmap?) -> Unit) {
        if (isBlockedApp() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onDone(null)
            return
        }
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                Executors.newSingleThreadExecutor(),
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        result.hardwareBuffer.close()
                        onDone(soft)
                    }

                    override fun onFailure(errorCode: Int) {
                        onDone(null)
                    }
                }
            )
        } catch (_: Exception) {
            onDone(null)
        }
    }
}
