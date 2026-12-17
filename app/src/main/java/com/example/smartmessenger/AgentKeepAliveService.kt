package com.example.smartmessenger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

class AgentKeepAliveService : Service() {
    private val channelId = "agent_background_status"
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, "حالة وكيل المراسلات", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        builder.setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("وكيل المراسلات يعمل")
            .setContentText("مراقبة إشعارات الرسائل مفعّلة في الخلفية")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
        startForeground(4101, builder.build())
        SecurePrefs(this).setAgentStatus("الوكيل يعمل بالخلفية؛ بانتظار إشعار رسالة")
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!SecurePrefs(this).getBoolean("agent_background", false)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        SecurePrefs(this).setAgentStatus("خدمة الخلفية توقفت")
        super.onDestroy()
    }
}