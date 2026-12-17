package com.example.smartmessenger

import android.app.Activity
import android.os.Build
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
        prefs = SecurePrefs(this)
        store = MessageStore(this)
        migrateDeprecatedModelIds()
        buildScreen()
    }

    override fun onResume() {
        super.onResume()
        refreshAgentStatus()
    }

    private fun migrateDeprecatedModelIds() {
        val oldMain = prefs.getString("main_model", "gemini-2.5-flash")
        val oldQuick = prefs.getString("quick_model", "gemini-2.5-flash")
        if (oldMain == "gemini-2.5-pro") prefs.putString("main_model", "gemini-2.5-flash")
        if (oldQuick == "gemini-2.5-flash-lite") prefs.putString("quick_model", "gemini-2.5-flash")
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
        mainModel = EditText(this).apply { hint = "النموذج الرئيسي"; setText(prefs.getString("main_model", "gemini-2.5-flash")) }
        root.addView(mainModel, params())
        quickModel = EditText(this).apply { hint = "نموذج المهام السريعة"; setText(prefs.getString("quick_model", "gemini-2.5-flash")) }
        root.addView(quickModel, params())
        root.addView(Button(this).apply { text = "حفظ الإعدادات"; setOnClickListener { saveCurrent(); status.text = "تم حفظ المفتاح وإعدادات النماذج محلياً." } }, params())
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
        root.addView(label("2. صلاحيات الوصول للمراسلات", 19, true))
        root.addView(Button(this).apply { text = "فتح إعداد الوصول إلى الإشعارات"; setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }, params())
        root.addView(Button(this).apply {
            text = "تفعيل قراءة المحادثة المفتوحة"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, params())
        root.addView(label("فعّل خدمة «وكيل المراسلات الذكي» من إعدادات إمكانية الوصول. تقرأ الخدمة النص الظاهر فقط داخل المحادثة المفتوحة في WhatsApp وMessenger وInstagram وTelegram عندما تعرضه واجهة التطبيق. تنشئ مسودة ولا ترسل تلقائياً من قراءة الشاشة؛ لا تقرأ المحادثات المغلقة أو قواعد بيانات التطبيقات.", 13))
        val auto = Switch(this).apply {
            text = "تفعيل الرد التلقائي عبر زر رد الإشعار (عند توفره)"
            isChecked = prefs.getBoolean("auto_reply", false)
            setOnCheckedChangeListener { _, checked -> prefs.putBoolean("auto_reply", checked) }
        }
        root.addView(auto, params())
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
        root.addView(Switch(this).apply {
            text = "تشغيل الوكيل في الخلفية مع إشعار دائم"
            isChecked = prefs.getBoolean("agent_background", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.putBoolean("agent_background", checked)
                if (checked) {
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4102)
                    }
                    try { val serviceIntent = Intent(this@MainActivity, AgentKeepAliveService::class.java); if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent) }
                    catch (e: Exception) { prefs.setAgentStatus("فشل تشغيل الخلفية: " + (e.message ?: "خطأ")) }
                } else {
                    stopService(Intent(this@MainActivity, AgentKeepAliveService::class.java))
                    prefs.setAgentStatus("الوكيل متوقف يدوياً")
                }
                refreshAgentStatus()
            }
        }, params())
        root.addView(Button(this).apply { text = "تحديث حالة الوكيل"; setOnClickListener { refreshAgentStatus() } }, params())
        status = label("الحالة: جاهز للإعداد", 14, true); root.addView(status, params())
        root.addView(label("مفتاح API مشفر باستخدام Android Keystore. ذاكرة الأشخاص محلية. النصوص التي تجمعها خدمة الوصول تبقى على الجهاز وتُرسل إلى Gemini عند إنشاء الرد.", 12))
        showMemory(root)
        refreshAgentStatus()
    }

    private fun refreshAgentStatus() { if (::status.isInitialized) status.text = "آخر حالة: " + prefs.agentStatus() }
    private fun saveCurrent() {
        prefs.saveApiKey(keyInput.text.toString().trim())
        prefs.putString("main_model", mainModel.text.toString().trim().ifBlank { "gemini-2.5-flash" })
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