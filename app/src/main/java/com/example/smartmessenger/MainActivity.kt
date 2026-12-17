package com.example.smartmessenger

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: SecurePrefs
    private lateinit var store: MessageStore
    private lateinit var keyInput: EditText
    private lateinit var mainModel: EditText
    private lateinit var quickModel: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = SecurePrefs(this); store = MessageStore(this); buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 32); setBackgroundColor(0xFFF5F7FA.toInt()) }
        scroll.addView(root); setContentView(scroll)
        root.addView(label("وكيل المراسلات الذكي", 25, true))
        root.addView(label("يفهم الرسائل، يتذكر سياق كل شخص، ويقترح أو يرسل الردود المسموح بها.", 14))
        root.addView(label("1. إعداد Gemini API", 19, true))
        keyInput = EditText(this).apply { hint = "مفتاح Gemini API"; inputType = 129; setText(prefs.apiKey()) }
        root.addView(keyInput, params())
        mainModel = EditText(this).apply { hint = "النموذج الرئيسي"; setText(prefs.getString("main_model", "gemini-2.5-pro")) }
        root.addView(mainModel, params())
        quickModel = EditText(this).apply { hint = "نموذج المهام السريعة"; setText(prefs.getString("quick_model", "gemini-2.5-flash")) }
        root.addView(quickModel, params())
        root.addView(Button(this).apply { text = "حفظ الإعدادات"; setOnClickListener { saveCurrent(); status.text = "تم حفظ المفتاح محلياً بصورة مشفرة." } }, params())
        root.addView(Button(this).apply {
            text = "اختبار اتصال Gemini"
            setOnClickListener {
                saveCurrent(); status.text = "جارٍ اختبار الاتصال..."
                Thread {
                    try { val reply = GeminiClient.test(prefs.apiKey(), mainModel.text.toString().trim()); runOnUiThread { status.text = "نجح الاتصال: $reply" } }
                    catch (e: Exception) { runOnUiThread { status.text = "فشل الاتصال: " + (e.message ?: "خطأ غير معروف") } }
                }.start()
            }
        }, params())
        root.addView(label("2. صلاحيات الرسائل", 19, true))
        root.addView(Button(this).apply { text = "فتح إعداد الوصول إلى الإشعارات"; setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }, params())
        val auto = Switch(this).apply {
            text = "تفعيل الرد التلقائي للرسائل الآمنة"
            isChecked = prefs.getBoolean("auto_reply", false)
            setOnCheckedChangeListener { _, checked -> prefs.putBoolean("auto_reply", checked) }
        }
        root.addView(auto, params())
        root.addView(label("الرد التلقائي مغلق افتراضياً. يعمل فقط إذا أتاح تطبيق المراسلة زر رد سريع في الإشعار. الرسائل الحساسة تتحول إلى مسودة ولا ترسل تلقائياً.", 13))
        root.addView(label("3. ذاكرة الأشخاص", 19, true))
        root.addView(Button(this).apply { text = "تحديث قائمة الذاكرة"; setOnClickListener { showMemory(root) } }, params())
        root.addView(Button(this).apply {
            text = "مسح جميع المحادثات والذاكرة والمسودات"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity).setTitle("تأكيد مسح الذاكرة")
                    .setMessage("سيتم حذف سجل المحادثات وملفات الأشخاص والمسودات من هذا الهاتف.")
                    .setNegativeButton("إلغاء", null).setPositiveButton("مسح") { _, _ -> store.clearMemory(); status.text = "تم مسح الذاكرة المحلية." }.show()
            }
        }, params())
        status = label("الحالة: جاهز للإعداد", 14, true); root.addView(status, params())
        root.addView(label("مفتاح API مشفر باستخدام Android Keystore. ذاكرة الأشخاص محلية. لا ترسل بيانات حساسة تلقائياً.", 12))
        showMemory(root)
    }

    private fun saveCurrent() {
        prefs.saveApiKey(keyInput.text.toString().trim())
        prefs.putString("main_model", mainModel.text.toString().trim().ifBlank { "gemini-2.5-pro" })
        prefs.putString("quick_model", quickModel.text.toString().trim().ifBlank { "gemini-2.5-flash" })
    }
    private fun showMemory(root: LinearLayout) {
        root.addView(label("الأشخاص الذين لهم ذاكرة محفوظة:", 15, true))
        store.recentProfiles().forEach { (name, notes) -> root.addView(label("• $name\n$notes", 12)) }
    }
    private fun label(text: String, size: Int, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text; textSize = size.toFloat(); setTextColor(0xFF17212B.toInt())
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, 10, 0, 10)
    }
    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
}
