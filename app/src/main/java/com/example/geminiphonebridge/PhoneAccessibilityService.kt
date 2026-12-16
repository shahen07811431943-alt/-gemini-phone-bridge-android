package com.example.geminiphonebridge

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { super.onServiceConnected(); instance = this }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (!ObservationStore.isEnabled(this)) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in GEMINI_PACKAGES) return
        val root = rootInActiveWindow ?: return
        val lines = mutableListOf<String>()
        collectVisibleNodes(root, lines, 0)
        if (lines.isEmpty()) return
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        val type = AccessibilityEvent.eventTypeToString(event.eventType)
        ObservationStore.append(this, "[$time] $pkg | $type\n" + lines.joinToString("\n"))
    }

    private fun collectVisibleNodes(node: AccessibilityNodeInfo, output: MutableList<String>, depth: Int) {
        if (output.size >= 120 || depth > 18) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val viewId = node.viewIdResourceName.orEmpty()
        if (text.isNotEmpty() || desc.isNotEmpty()) {
            output.add("${"  ".repeat(depth.coerceAtMost(8))}[${node.className}] text=\"${text.take(500)}\" desc=\"${desc.take(250)}\" id=$viewId clickable=${node.isClickable} editable=${node.isEditable}")
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectVisibleNodes(child, output, depth + 1)
            if (output.size >= 120) break
        }
    }

    override fun onInterrupt() = Unit
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        return findScrollable(root)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
    }
    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun setFocusedText(value: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findFocusedEditable(root) ?: return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }
    private fun findFocusedEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFocusedEditable(child)
            if (found != null) return found
        }
        return null
    }
    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollable(child)
            if (found != null) return found
        }
        return null
    }

    companion object {
        private val GEMINI_PACKAGES = setOf("com.google.android.apps.bard", "com.google.android.apps.gemini")
        @Volatile var instance: PhoneAccessibilityService? = null
            private set
        fun isConnected() = instance != null
        fun insertText(value: String): Boolean = instance?.setFocusedText(value) ?: false
    }
}
