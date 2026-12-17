package com.example.smartmessenger

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ChatLine(val sender: String, val body: String, val direction: String, val time: Long)

class MessageStore(context: Context) : SQLiteOpenHelper(context, "messenger_memory.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT NOT NULL, package_name TEXT, body TEXT NOT NULL, direction TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX message_sender_time ON messages(sender, created_at)")
        db.execSQL("CREATE TABLE profiles(sender TEXT PRIMARY KEY, notes TEXT NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE drafts(id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT NOT NULL, reply TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX draft_time ON drafts(created_at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun addMessage(sender: String, packageName: String, body: String, direction: String) {
        writableDatabase.insert("messages", null, ContentValues().apply {
            put("sender", sender); put("package_name", packageName); put("body", body)
            put("direction", direction); put("created_at", System.currentTimeMillis())
        })
    }

    fun hasRecentMessage(sender: String, body: String, withinMs: Long): Boolean {
        val since = System.currentTimeMillis() - withinMs
        readableDatabase.rawQuery(
            "SELECT 1 FROM messages WHERE sender=? AND body=? AND created_at>=? LIMIT 1",
            arrayOf(sender, body, since.toString())
        ).use { return it.moveToFirst() }
    }

    fun history(sender: String, limit: Int = 8): List<ChatLine> {
        val rows = mutableListOf<ChatLine>()
        readableDatabase.rawQuery(
            "SELECT sender,body,direction,created_at FROM messages WHERE sender=? ORDER BY created_at DESC LIMIT ?",
            arrayOf(sender, limit.toString())
        ).use { c ->
            while (c.moveToNext()) rows.add(ChatLine(c.getString(0), c.getString(1), c.getString(2), c.getLong(3)))
        }
        return rows.reversed()
    }

    fun profile(sender: String): String {
        readableDatabase.rawQuery("SELECT notes FROM profiles WHERE sender=?", arrayOf(sender)).use {
            return if (it.moveToFirst()) it.getString(0).takeLast(1000) else ""
        }
    }

    fun updateProfile(sender: String, note: String) {
        if (note.isBlank()) return
        val old = profile(sender)
        val combined = (if (old.isBlank()) note else old + "\n" + note).takeLast(2500)
        writableDatabase.insertWithOnConflict("profiles", null, ContentValues().apply {
            put("sender", sender); put("notes", combined); put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun saveDraft(sender: String, reply: String) {
        if (reply.isBlank()) return
        writableDatabase.insert("drafts", null, ContentValues().apply {
            put("sender", sender); put("reply", reply); put("created_at", System.currentTimeMillis())
        })
    }

    fun recentProfiles(): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery("SELECT sender,notes FROM profiles ORDER BY updated_at DESC LIMIT 30", null).use {
            while (it.moveToNext()) rows.add(it.getString(0) to it.getString(1))
        }
        return rows
    }

    fun recentDrafts(limit: Int = 30): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery(
            "SELECT sender,reply FROM drafts ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use {
            while (it.moveToNext()) rows.add(it.getString(0) to it.getString(1))
        }
        return rows
    }

    fun clearMemory() {
        writableDatabase.delete("messages", null, null)
        writableDatabase.delete("profiles", null, null)
        writableDatabase.delete("drafts", null, null)
    }
}
