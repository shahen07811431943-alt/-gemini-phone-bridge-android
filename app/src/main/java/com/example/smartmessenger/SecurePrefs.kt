package com.example.smartmessenger

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecurePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("agent_settings", Context.MODE_PRIVATE)
    private val alias = "smart_messenger_api_key_v1"
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    fun saveApiKey(value: String) {
        if (value.isBlank()) { prefs.edit().remove("api_key").apply(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("api_key", Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }
    fun apiKey(): String = try {
        val packed = Base64.decode(prefs.getString("api_key", "") ?: "", Base64.NO_WRAP)
        require(packed.size > 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
    } catch (_: Exception) { "" }
    fun putString(name: String, value: String) = prefs.edit().putString(name, value).apply()
    fun getString(name: String, fallback: String) = prefs.getString(name, fallback) ?: fallback
    fun putBoolean(name: String, value: Boolean) = prefs.edit().putBoolean(name, value).apply()
    fun getBoolean(name: String, fallback: Boolean = false) = prefs.getBoolean(name, fallback)
    fun setAgentStatus(value: String) { prefs.edit().putString("agent_status", value).putLong("agent_status_time", System.currentTimeMillis()).apply() }
    fun agentStatus(): String = prefs.getString("agent_status", "لم يبدأ الوكيل بعد") ?: "لم يبدأ الوكيل بعد"
    fun agentStatusTime(): Long = prefs.getLong("agent_status_time", 0L)
}
