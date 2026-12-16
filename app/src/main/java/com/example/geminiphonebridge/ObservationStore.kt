package com.example.geminiphonebridge

import android.content.Context

object ObservationStore {
    private const val PREFS = "gemini_observation"
    private const val ENABLED = "enabled"
    private const val LOG = "visible_log"
    private const val MAX_CHARS = 28000

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false)
    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
    }
    fun append(context: Context, entry: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val combined = (prefs.getString(LOG, "").orEmpty() + "\n\n" + entry).takeLast(MAX_CHARS)
        prefs.edit().putString(LOG, combined).apply()
    }
    fun read(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LOG, "").orEmpty()
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(LOG).apply()
    }
}
