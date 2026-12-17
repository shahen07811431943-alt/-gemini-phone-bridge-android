package com.example.smartmessenger

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.security.MessageDigest
import java.util.concurrent.Executors

class IncomingNotificationService : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var settings: SecurePrefs
    private lateinit var store: MessageStore

    override fun onCreate() {
        super.onCreate()
        settings = SecurePrefs(this)
        store = MessageStore(this)
        migrateModelIds()
    }

    private fun migrateModelIds() {
        if (settings.getString("main_model", "gemini-3.8-flash") == "gemini-2.5-pro")
            settings.putString("main_model", "gemini-3.8-flash")
        if (settings.getString("quick_model", "gemini-3.5-flash-lite") == "gemini-2.5-flash")
            settings.putString("quick_model", "gemini-3.5-flash-lite")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val sender = (extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "").trim()
        val message = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "").trim()
        if (sender.isBlank() || message.isBlank() || isGenericNotification(message)) return

        // Deduplicate identical content, but do not discard an edited notification update.
        val contactKey = sbn.packageName + "::" + sender
        val eventKey = sha256(sbn.key + "|" + message)
        if (settings.getString("last_event_$eventKey", "").isNotBlank()) return
        settings.putString("last_event_$eventKey", System.currentTimeMillis().toString())
        store.addMessage(contactKey, sbn.packageName, message, "IN")
        if (settings.apiKey().isBlank()) return

        val autoEnabledAtArrival = settings.getBoolean("auto_reply", false)
        val replyAction = if (autoEnabledAtArrival) findReplyAction(notification.actions) else null
        executor.execute {
            try {
                val model = if (message.length < 100)
                    settings.getString("quick_model", "gemini-3.5-flash-lite")
                else settings.getString("main_model", "gemini-3.8-flash")

                val result = GeminiClient.createReply(
                    settings.apiKey(), model, store.history(contactKey), store.profile(contactKey)
                )
                val reply = result.optString("reply", "").trim()
                val note = result.optString("memory_update", "").trim()
                if (note.isNotBlank()) store.updateProfile(contactKey, note)
                if (reply.isBlank()) return@execute

                val stillEnabled = settings.getBoolean("auto_reply", false)
                val maySend = autoEnabledAtArrival && stillEnabled &&
                    replyAction != null && result.optBoolean("auto_send", false) &&
                    !isSensitive(message) && !isSensitive(reply)

                if (!maySend) {
                    store.saveDraft(contactKey, reply)
                    return@execute
                }

                // A successful PendingIntent dispatch is NOT proof that the remote server delivered it.
                if (sendInlineReply(replyAction!!, reply)) {
                    store.addMessage(contactKey, sbn.packageName, reply, "OUT_DISPATCHED")
                } else {
                    store.saveDraft(contactKey, reply)
                }
            } catch (e: Exception) {
                // Keep failures visible in local history rather than silently pretending success.
                store.saveDraft(contactKey, "تعذر إنشاء الرد: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private fun findReplyAction(actions: Array<Notification.Action>?): Notification.Action? {
        return actions.orEmpty().firstOrNull { action ->
            val inputs = action.remoteInputs ?: return@firstOrNull false
            inputs.any { it.allowFreeFormInput && it.resultKey.isNotBlank() }
        }
    }

    private fun isGenericNotification(message: String): Boolean {
        val value = message.trim().lowercase()
        return value == "رسالة جديدة" || value == "new message" ||
            value == "you have a new message" || value == "لديك رسالة جديدة"
    }

    private fun isSensitive(text: String): Boolean {
        val s = text.lowercase()
        val blocked = listOf(
            "password", "رمز", "كود", "otp", "verification", "تحويل", "حوالة",
            "دفع", "فلوس", "مال", "bank", "بنك", "شراء", "عقد", "موافقة",
            "مريض", "دواء", "طبي", "قانون", "اتفاق", "حساب", "بطاقة",
            "رقم سري", "secret", "invoice", "payment", "send money",
            "موقعك", "عنوانك", "هوية", "جواز", "راتب", "استقالة", "وظيفة",
            "emergency", "طوارئ", "تهديد", "طلاق", "زواج"
        )
        return blocked.any { s.contains(it) }
    }

    private fun sendInlineReply(action: Notification.Action, reply: String): Boolean {
        return try {
            val input = action.remoteInputs
                ?.firstOrNull { it.allowFreeFormInput && it.resultKey.isNotBlank() }
                ?: return false
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(input.resultKey, reply) }
            RemoteInput.addResultsToIntent(arrayOf(input), intent, results)
            action.actionIntent.send(this, 0, intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
