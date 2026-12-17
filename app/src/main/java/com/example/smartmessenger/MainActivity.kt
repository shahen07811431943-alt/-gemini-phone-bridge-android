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
    private lateinit var memoryContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = SecurePrefs(this)
        store = MessageStore(this)
        migrateDeprecatedModelIds()
        buildScreen()
    }

    private fun migrateDeprecatedModelIds() {
        val oldMain = prefs.getString("main_model", "gemini-3.5-flash-lite")
        val oldQuick = prefs.getString("quick_model", "gemini-3.5-flash-lite")
        if (oldMain == "gemini-2.5-pro" || oldMain == "gemini-2.5-flash") prefs.putString("main_model", "gemini-3.5-flash-lite")
        if (oldQuick == "gemini-2.5-flash" || oldQuick == "gemini-2.5-flash-lite") prefs.putString("quick_model", "gemini-3.5-flash-lite")
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 32); setBackgroundColor(0xFFF5F7FA.toInt()) }
        scroll.addView(root)
        setContentView(scroll)
        root.addView(label("وكيل المراسلات الذكي", 25, true))
        root.addView(label("يفهم الرسائل، يتذكر سياق كل شخص، ويقترح أو يرسل الردود المسموح بها.", 14))
        root.addView(label("1. إعداد Gemini API", 19, true))
        keyInput = EditText(this).apply { hint = "مفتاح Gemini API"; inputType = 129; setText(prefs.apiKey()) }
        root.addView(keyInput, params())
        mainModel = EditText(this).apply { hint = "النموذج الرئيسي"; setText(prefs.getString("main_model", "gemini-3.5-flash-lite")) }
        root.addView(mainModel, params())
        quickModel = EditText(this).apply { hint = "نموذج المهام السريعة"; setText(prefs.getString("quick_model", "gemini-3.5-flash-lite")) }
        root.addView(quickModel, params())
        root.addView(Button(this).apply { text = "حفظ الإعدادات"; setOnClickListener { saveCurrent(); status.text = "تم حفظ المفتاح وإعدادات النماذج محلياً." } }, params())
        root.addView(Button(this).apply {
            text = "اختبار اتصال Gemini"
            setOnClickListener {
                saveCurrent(); status.text = "جارٍ اختبار الاتصال..."
                Thread {
                    try { val reply = GeminiClient.test(prefs.apiKey(), quickModel.text.toString().trim()); runOnUiThread { status.text = "نجح اتصال API: $reply" } }
                    catch (e: Exception) { runOnUiThread { status.text = "فشل الاتصال: " + (e.message ?: "خطأ غير معروف") } }
                }.start()
            }
        }, params())

        root.addView(label("2. صلاحيات الوصول للمراسلات", 19, true))
        root.addView(Button(this).apply { text = "فتح إعداد الوصول إلى الإشعارات"; setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }, params())
        root.addView(Button(this).apply { text = "تفعيل قراءة المحادثة المفتوحة"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }, params())
        root.addView(label("فعّل خدمة «وكيل المراسلات الذكي» من إعدادات إمكانية الوصول. تقرأ الخدمة النص الظاهر فقط داخل المحادثة المفتوحة في WhatsApp وMessenger وInstagram وTelegram عندما تعرضه واجهة التطبيق. تنشئ مسودة ولا ترسل تلقائياً من قراءة الشاشة؛ لا تقرأ المحادثات المغلقة أو قواعد بيانات التطبيقات.", 13))
        root.addView(Switch(this).apply {
            text = "تفعيل الرد التلقائي عبر زر رد الإشعار (عند توفره)"
            isChecked = prefs.getBoolean("auto_reply", false)
            setOnCheckedChangeListener { _, checked -> prefs.putBoolean("auto_reply", checked) }
        }, params())

        root.addView(label("3. ذاكرة الأشخاص والمسودات", 19, true))
        root.addView(Button(this).apply { text = "تحديث الذاكرة والمسودات"; setOnClickListener { refreshMemory() } }, params())
        memoryContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(memoryContainer, params())
        root.addView(Button(this).apply {
            text = "مسح جميع المحادثات والذاكرة والمسودات"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity).setTitle("تأكيد مسح الذاكرة")
                    .setMessage("سيتم حذف سجل المحادثات وملفات الأشخاص والمسودات من هذا الهاتف.")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("مسح") { _, _ -> store.clearMemory(); refreshMemory(); status.text = "تم مسح الذاكرة المحلية." }.show()
            }
        }, params())

        status = label("الحالة: جاهز للإعداد", 14, true)
        root.addView(status, params())
        root.addView(label("مفتاح API يُحفظ مشفراً باستخدام Android Keystore. ذاكرة الأشخاص محلية. النصوص التي تجمعها خدمة الوصول قد تُرسل إلى Gemini عند إنشاء الرد. الإرسال عبر إشعار يعني أن Android قبل تمرير الرد إلى التطبيق الآخر، وليس دليلاً مستقلاً على وصوله للطرف الآخر.", 12))
        refreshMemory()
    }

    private fun saveCurrent() {
        prefs.saveApiKey(keyInput.text.toString().trim())
        prefs.putString("main_model", mainModel.text.toString().trim().ifBlank { "gemini-3.5-flash-lite" })
        prefs.putString("quick_model", quickModel.text.toString().trim().ifBlank { "gemini-3.5-flash-lite" })
    }

    private fun refreshMemory() {
        if (!::memoryContainer.isInitialized) return
        memoryContainer.removeAllViews()
        val profiles = store.recentProfiles()
        memoryContainer.addView(label("ملفات الأشخاص المحفوظة (" + profiles.size + "):", 15, true))
        if (profiles.isEmpty()) memoryContainer.addView(label("لا توجد ذاكرة محفوظة بعد.", 12))
        profiles.forEach { (name, notes) -> memoryContainer.addView(label("• " + name + "\n" + notes, 12)) }
        val drafts = store.recentDrafts()
        memoryContainer.addView(label("المسودات الأخيرة (" + drafts.size + "):", 15, true))
        if (drafts.isEmpty()) memoryContainer.addView(label("لا توجد مسودات بعد.", 12))
        drafts.forEachIndexed { index, pair ->
            memoryContainer.addView(label((index + 1).toString() + ". " + pair.first + "\n" + pair.second, 12))
        }
    }

    private fun label(text: String, size: Int, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text; textSize = size.toFloat(); setTextColor(0xFF17212B.toInt())
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, 10, 0, 10)
    }
    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
}
