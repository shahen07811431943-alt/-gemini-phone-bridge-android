package com.example.geminiphonebridge

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

data class GeminiStageResult(val success: Boolean, val message: String)

object GeminiApkStager {
    private val supportedPackages = listOf("com.google.android.apps.bard", "com.google.android.apps.gemini")

    @Suppress("DEPRECATION")
    fun stageInstalledGemini(context: Context): GeminiStageResult {
        val pm = context.packageManager
        var appInfo: android.content.pm.ApplicationInfo? = null
        var packageName: String? = null
        for (candidate in supportedPackages) {
            try {
                appInfo = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getApplicationInfo(candidate, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
                } else {
                    pm.getApplicationInfo(candidate, PackageManager.GET_META_DATA)
                }
                packageName = candidate
                break
            } catch (_: PackageManager.NameNotFoundException) { }
        }
        val info = appInfo ?: return GeminiStageResult(false, "لم أعثر على حزمة Gemini المعروفة. ثبّت Gemini الرسمي من Google Play ثم أعد المحاولة.")
        val sources = mutableListOf<File>()
        info.sourceDir?.let { sources.add(File(it)) }
        info.splitSourceDirs?.forEach { sources.add(File(it)) }
        if (sources.isEmpty() || sources.any { !it.isFile }) {
            return GeminiStageResult(false, "وجدت التطبيق لكن تعذر الوصول إلى ملفات APK الخاصة به.")
        }
        val destination = File(context.noBackupFilesDir, "gemini-staging").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val copied = mutableListOf<String>()
        try {
            sources.forEachIndexed { index, source ->
                val target = File(destination, if (index == 0) "base.apk" else "split_" + index + ".apk")
                FileInputStream(source).use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
                copied.add(target.name + ": " + target.length() + " bytes, SHA-256=" + sha256(target))
            }
        } catch (e: Exception) {
            destination.deleteRecursively()
            return GeminiStageResult(false, "فشل نسخ ملفات التطبيق: " + e.javaClass.simpleName + ": " + (e.message ?: "خطأ غير معروف"))
        }
        val label = pm.getApplicationLabel(info).toString()
        val report = "التطبيق: " + label + "\nالحزمة: " + packageName + "\nعدد ملفات APK: " + copied.size +
            "\n\nتم حفظ نسخة محلية داخل مساحة التطبيق:\n" + destination.absolutePath + "\n\n" + copied.joinToString("\n") +
            "\n\nمهم: الملفات جُهّزت للفحص فقط. لم يتم تثبيتها داخل Renjana ولم يتم تشغيل Gemini داخل الحاوية بعد."
        return GeminiStageResult(true, report)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) { val count = input.read(buffer); if (count <= 0) break; digest.update(buffer, 0, count) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}