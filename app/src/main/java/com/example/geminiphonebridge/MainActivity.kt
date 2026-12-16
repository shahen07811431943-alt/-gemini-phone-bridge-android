package com.example.geminiphonebridge

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.media.projection.MediaProjectionManager

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var command: EditText
    private val captureRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 20)
            setBackgroundColor(0xFFF7F7FB.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(TextView(this).apply {
            text = "Gemini Phone Bridge"
            textSize = 26f
            setTextColor(0xFF202124.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        }, matchWrap())
        content.addView(label("جسر مساعد لتطبيق Gemini الرسمي على هاتفك."))
        content.addView(label("هذا التطبيق لا يستبدل Gemini ولا ينسخ واجهته. افتح Gemini الرسمي ثم امنح الصلاحيات التي تحتاجها."))
        content.addView(actionButton("فتح تطبيق Gemini الرسمي") { openGemini() })
        content.addView(actionButton("اكتشاف Gemini المثبّت وتجهيز ملفاته للفحص") { prepareGeminiFiles() })
        content.addView(label("استيراد الملفات هنا مرحلة تحضير فقط؛ تشغيل Gemini داخل الحاوية الافتراضية لم يُربط بعد."))
        content.addView(actionButton(if (ObservationStore.isEnabled(this)) "إيقاف مراقبة محادثة Gemini" else "بدء مراقبة واجهة ومحادثة Gemini") {
            val enabled = !ObservationStore.isEnabled(this)
            ObservationStore.setEnabled(this, enabled)
            toast(if (enabled) "بدأ الرصد المحلي للنصوص الظاهرة في Gemini" else "تم إيقاف الرصد")
            buildScreen()
        })
        content.addView(actionButton("عرض سجل ما ظهر من Gemini") { showObservationLog() })
        content.addView(actionButton("مسح سجل الرصد المحفوظ") {
            ObservationStore.clear(this)
            toast("تم مسح سجل الرصد المحلي")
        })
        content.addView(actionButton("تفعيل خدمة إمكانية الوصول") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        content.addView(actionButton("السماح بالتقاط الشاشة") { requestScreenCapture() })
        content.addView(actionButton("إيقاف التقاط الشاشة") {
            startService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
        })
        content.addView(label("أوامر محلية على الواجهة الحالية"))
        command = EditText(this).apply {
            hint = "اكتب نصاً لإدخاله في الحقل المحدد حالياً"
            textSize = 16f
            minLines = 2
            setPadding(14, 10, 14, 10)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        content.addView(command, matchWrap())
        content.addView(actionButton("إدخال النص في الحقل المحدد") {
            val value = command.text.toString()
            if (value.isBlank()) toast("اكتب النص أولاً")
            else if (PhoneAccessibilityService.insertText(value)) toast("تم إرسال النص إلى الحقل المحدد")
            else toast("فعّل خدمة إمكانية الوصول وحدد حقلاً قابلاً للتحرير")
        })
        content.addView(actionButton("تمرير الشاشة للأسفل") { accessibilityAction { it.scrollForward() } })
        content.addView(actionButton("رجوع") { accessibilityAction { it.goBack() } })
        content.addView(actionButton("الرئيسية") { accessibilityAction { it.goHome() } })
        content.addView(label("الحالة"))
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF3C4043.toInt())
            setPadding(12, 14, 12, 14)
            setBackgroundColor(0xFFE8EAED.toInt())
            text = currentStatus()
        }
        content.addView(status, matchWrap())
        content.addView(label("الخصوصية: لقطات الشاشة لا تُرسل إلى أي خادم في هذه النسخة. التحكم محلي وبعد موافقتك وتفعيل خدمة إمكانية الوصول."))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) status.text = currentStatus()
    }


    private fun showObservationLog() {
        val view = TextView(this).apply {
            text = ObservationStore.read(this@MainActivity).ifBlank { "لا توجد أحداث محفوظة بعد. شغّل المراقبة وافتح Gemini وتفاعل معه." }
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(20, 16, 20, 16)
        }
        val scroll = ScrollView(this).apply { addView(view) }
        android.app.AlertDialog.Builder(this).setTitle("سجل واجهة Gemini (محلي)")
            .setView(scroll).setPositiveButton("إغلاق", null).show()
    }

    private fun currentStatus(): String {
        val capture = if (ScreenCaptureService.isRunning) "يعمل" else "متوقف"
        val access = if (PhoneAccessibilityService.isConnected()) "مفعّلة" else "غير مفعّلة"
        return "التقاط الشاشة: " + capture + "\nإمكانية الوصول: " + access
    }

    private fun prepareGeminiFiles() {
        Thread {
            val result = GeminiApkStager.stageInstalledGemini(this)
            runOnUiThread {
                android.app.AlertDialog.Builder(this)
                    .setTitle(if (result.success) "تم تجهيز ملفات Gemini" else "لم يتم العثور على Gemini")
                    .setMessage(result.message)
                    .setPositiveButton("حسناً", null)
                    .show()
            }
        }.start()
    }

    private fun openGemini() {
        val candidates = listOf("com.google.android.apps.bard", "com.google.android.apps.gemini")
        for (pkg in candidates) {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                return
            }
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.bard")))
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.bard")))
        }
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Legacy callback supports a wide range of Android versions")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            toast("بدأت جلسة التقاط الشاشة محلياً")
        }
    }

    private fun accessibilityAction(action: (PhoneAccessibilityService) -> Boolean) {
        val service = PhoneAccessibilityService.instance
        if (service == null) toast("فعّل خدمة إمكانية الوصول أولاً")
        else if (!action(service)) toast("تعذر تنفيذ الإجراء في الشاشة الحالية")
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 15f
        setTextColor(0xFF303134.toInt())
        setPadding(4, 12, 4, 12)
    }

    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
        layoutParams = matchWrap().apply { bottomMargin = 7 }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
