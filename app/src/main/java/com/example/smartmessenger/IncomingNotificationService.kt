package com.example.smartmessenger

import android.app.Notification
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.app.RemoteInput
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
        val extras = sbn.notification.extras ?: return
        val sender = (extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "").trim()
        val message = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "").trim()
        if (sender.isBlank() || message.isBlank() || message == "رسالة جديدة" || message == "New message") return
        val lastKey = settings.getString("last_notification_key", "")
        val lastAt = settings.getString("last_notification_time", "0").toLongOrNull() ?: 0L
        if (lastKey == sbn.key && System.currentTimeMillis() - lastAt < 20000) return
        settings.putString("last_notification_key", sbn.key)
        settings.putString("last_notification_time", System.currentTimeMillis().toString())
        val contactKey = sbn.packageName + "::" + sender
        store.addMessage(contactKey, sbn.packageName, message, "IN")
        if (settings.apiKey().isBlank()) return
        val autoEnabled = settings.getBoolean("auto_reply", false)
        val replyAction = if (autoEnabled) (sbn.notification.actions ?: emptyArray()).firstOrNull { !it.remoteInputs.isNullOrEmpty() } else null
        executor.execute {
            try {
                val model = if (message.length < 100) settings.getString("quick_model", "gemini-3.5-flash-lite")
                    else settings.getString("main_model", "gemini-3.8-flash")
                val result = GeminiClient.createReply(settings.apiKey(), model, store.history(contactKey), store.profile(contactKey))
                val reply = result.optString("reply", "").trim()
                val note = result.optString("memory_update", "").trim()
                if (note.isNotBlank()) store.updateProfile(contactKey, note)
                if (reply.isBlank()) return@execute
                if (!autoEnabled || replyAction == null || !result.optBoolean("auto_send", false) || isSensitive(message) || !settings.getBoolean("auto_reply", false)) {
                    store.saveDraft(contactKey, reply); return@execute
                }
                if (sendInlineReply(replyAction, reply)) store.addMessage(contactKey, sbn.packageName, reply, "OUT")
                else store.saveDraft(contactKey, reply)
            } catch (_: Exception) { /* Fail closed: no automatic reply on errors. */ }
        }
    }

    private fun isSensitive(text: String): Boolean {
        val s = text.lowercase()
        return listOf("password", "رمز", "كود", "otp", "verification", "تحويل", "حوالة", "دفع", "فلوس", "مال", "bank", "بنك", "شراء", "عقد", "موافقة", "مريض", "دواء", "طبي", "قانون", "اتفاق")
            .any { s.contains(it) }
    }

    private fun sendInlineReply(action: Notification.Action, reply: String): Boolean {
        return try {
            val inputs = action.remoteInputs ?: return false
            val intent = Intent()
            val results = Bundle()
            inputs.forEach { results.putCharSequence(it.resultKey, reply) }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            action.actionIntent.send(this, 0, intent)
            true
        } catch (_: Exception) { false }
    }
}
