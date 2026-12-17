package com.example.smartmessenger

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiClient {
    fun createReply(apiKey: String, model: String, history: List<ChatLine>, profile: String): JSONObject {
        require(apiKey.isNotBlank()) { "أدخل مفتاح Gemini API أولاً" }
        val system = """
أنت وكيل مراسلات شخصي. اكتب رداً طبيعياً مناسباً للرسالة الأخيرة، باللغة نفسها وبأسلوب صاحب الهاتف.
استخدم سجل المحادثة وملف هذا الشخص لفهم السياق. لا تخترع حقائق ولا تدّع أنك صاحب الهاتف في أمور لم يصرح بها.
ملف المرسل: $profile
أعد JSON فقط بهذه المفاتيح: reply (نص الرد)، auto_send (true فقط إذا كان الرد عادياً منخفض المخاطر ويمكن إرساله دون موافقة)، memory_update (ملاحظات موجزة مؤكدة أو تفضيلات واضحة عن المرسل).
اطلب الموافقة دائماً ولا ترسل تلقائياً عند وجود مال أو تحويلات أو شراء أو كلمات مرور أو رموز تحقق أو بيانات بنكية أو طبية أو قانونية أو التزامات أو موافقات أو قرارات حساسة أو غموض جوهري. لا تطلب مطلقاً من الطرف الآخر بيانات سرية.
إذا كانت الرسالة لا تتطلب رداً، اجعل reply فارغاً وauto_send=false.
""".trimIndent()
        val contents = JSONArray()
        history.forEach { line ->
            contents.put(JSONObject().put("role", if (line.direction == "OUT") "model" else "user")
                .put("parts", JSONArray().put(JSONObject().put("text", line.body))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.65).put("responseMimeType", "application/json"))
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000
            doOutput = true; setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("Gemini HTTP $code: " + runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty())
            val text = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            return JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        } finally { connection.disconnect() }
    }
    fun test(apiKey: String, model: String): String {
        val result = createReply(apiKey, model, listOf(ChatLine("اختبار", "اكتب عبارة: الاتصال ناجح", "IN", System.currentTimeMillis())), "")
        return result.optString("reply", "تم الاتصال، لكن لم يصل نص رد.")
    }
}
