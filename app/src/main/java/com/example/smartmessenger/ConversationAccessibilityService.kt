package com.example.smartmessenger

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Reads only text exposed by the currently visible accessibility tree.
 * It cannot inspect private app databases or hidden/closed conversations.
 */
class ConversationAccessibilityService : AccessibilityService() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var store: MessageStore
    private lateinit var prefs: SecurePrefs
    private val lastRun = AtomicLong(0L)
    private val supportedPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.facebook.orca",
        "com.instagram.android",
        "org.telegram.messenger",
        "org.telegram.messenger.web"
    )
    private val ignoredLabels = setOf(
        "send", "إرسال", "reply", "رد", "message", "رسالة",
        "type a message", "اكتب رسالة", "online", "متصل", "typing", "يكتب..."
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = MessageStore(this)
        prefs = SecurePrefs(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in supportedPackages || pkg == packageName) return
        if (!::store.isInitialized || !::prefs.isInitialized || prefs.apiKey().isBlank()) return

        val now = System.currentTimeMillis()
        val previous = lastRun.get()
        if (now - previous < 1200L || !lastRun.compareAndSet(previous, now)) return

        val root = rootInActiveWindow ?: return
        val visible = ArrayList<String>()
        collectVisibleText(root, visible, 0)
        if (visible.size < 2) return

        // The app-bar title is a best-effort conversation label, not a verified identity.
        val title = visible.firstOrNull { it.length in 2..70 && !isGeneric(it) } ?: pkg
        val contactKey = "$pkg::$title"
        val candidates = visible.filter { it != title && it.length >= 2 && !isGeneric(it) }
            .distinct().takeLast(30)
        if (candidates.isEmpty()) return

        // UI text alone cannot reliably tell incoming from outgoing bubbles.
        // Save it as OBSERVED and generate a draft; never auto-send from this heuristic.
        val unseen = candidates.filterNot { store.hasRecentMessage(contactKey, it, 24 * 60 * 60 * 1000L) }
        if (unseen.isEmpty()) return
        worker.execute {
            unseen.forEach { text ->
                try {
                    if (store.hasRecentMessage(contactKey, text, 24 * 60 * 60 * 1000L)) return@forEach
                    store.addMessage(contactKey, pkg, text, "OBSERVED")
                    val model = prefs.getString("quick_model", "gemini-2.5-flash")
                    prefs.setAgentStatus("قراءة نص ظاهر في محادثة مفتوحة؛ جارٍ التحليل")
                    val result = GeminiClient.createReply(prefs.apiKey(), model, store.history(contactKey), store.profile(contactKey))
                    val note = result.optString("memory_update", "").trim()
                    if (note.isNotBlank()) store.updateProfile(contactKey, note)
                    val reply = result.optString("reply", "").trim()
                    if (reply.isNotBlank()) { store.saveDraft(contactKey, reply); prefs.setAgentStatus("تم إنشاء مسودة من المحادثة المفتوحة") }
                } catch (e: Exception) {
                    prefs.setAgentStatus("فشل تحليل النص الظاهر: " + (e.message ?: e.javaClass.simpleName))
                }
            }
        }
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (depth > 35 || out.size >= 250) return
        if (node.isVisibleToUser) {
            val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
            if (text.length in 2..1200 && !isGeneric(text)) out.add(text)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectVisibleText(child, out, depth + 1)
            child.recycle()
        }
    }

    private fun isGeneric(value: String): Boolean {
        val s = value.trim().lowercase()
        return s in ignoredLabels || s.startsWith("last seen") || s.startsWith("آخر ظهور") ||
            s.startsWith("search") || s == "whatsapp" || s == "messenger" ||
            s == "instagram" || s == "telegram"
    }

    override fun onInterrupt() = Unit
}