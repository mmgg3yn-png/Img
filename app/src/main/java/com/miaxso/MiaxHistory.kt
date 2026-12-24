package com.miaxso

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MiaxHistoryEntry(
    val direction: String,
    val name: String,
    val bytes: Long,
    val timestamp: Long
) {
    val whenText: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

object MiaxHistory {
    private const val PREFS = "miax_transfer_history"
    private const val KEY = "items"
    @Synchronized fun add(context: Context, direction: String, name: String, bytes: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = JSONArray(prefs.getString(KEY, "[]"))
        val item = JSONObject().put("direction", direction).put("name", name.take(1000))
            .put("bytes", bytes).put("time", System.currentTimeMillis())
        val next = JSONArray()
        val start = (array.length() - 99).coerceAtLeast(0)
        for (i in start until array.length()) next.put(array.getJSONObject(i))
        next.put(item)
        prefs.edit().putString(KEY, next.toString()).apply()
    }
    @Synchronized fun read(context: Context): List<MiaxHistoryEntry> {
        val array = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        return (0 until array.length()).mapNotNull { i ->
            try {
                val o = array.getJSONObject(i)
                MiaxHistoryEntry(o.optString("direction"), o.optString("name"), o.optLong("bytes"), o.optLong("time"))
            } catch (_: Exception) { null }
        }
    }
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
