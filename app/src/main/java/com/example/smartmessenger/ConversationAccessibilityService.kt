package com.example.smartmessenger

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicLong

/**
 * Observes only text exposed in the currently visible accessibility tree.
 * Text direction and sender identity are not reliable across messaging apps,
 * so this service deliberately does not generate or send replies.
 */
class ConversationAccessibilityService : AccessibilityService() {
    private lateinit var prefs: SecurePrefs
    private val lastRun = AtomicLong(0L)
    private val supportedPackages = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca",
        "com.instagram.android", "org.telegram.messenger", "org.telegram.messenger.web"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = SecurePrefs(this)
        prefs.setAgentStatus("خدمة قراءة الشاشة متصلة؛ تنتظر فتح محادثة مدعومة")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !::prefs.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in supportedPackages || pkg == packageName) return
        val now = System.currentTimeMillis()
        val previous = lastRun.get()
        if (now - previous < 3000L || !lastRun.compareAndSet(previous, now)) return
        val root = rootInActiveWindow ?: return
        val visible = ArrayList<String>()
        collectVisibleText(root, visible, 0)
        if (visible.isNotEmpty()) {
            prefs.setAgentStatus("واجهة محادثة مفتوحة ظاهرة في $pkg؛ لا يمكن تمييز اتجاه الرسائل بأمان، لذلك لم تُنشأ مسودة تلقائية")
        }
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (depth > 30 || out.size >= 100) return
        if (node.isVisibleToUser) {
            val value = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
            if (value.length >= 2) out.add(value)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectVisibleText(child, out, depth + 1)
            child.recycle()
        }
    }

    override fun onInterrupt() = Unit
}