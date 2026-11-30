package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Detailed subject/topic segments saved from the shared exam stopwatch. */
class StudySessionLogRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)

    data class Entry(
        val date: String,
        val subject: String,
        val topic: String,
        val durationMs: Long
    )

    fun recent(): List<Entry> = runCatching {
        val array = JSONArray(prefs.getString(KEY_ENTRIES, "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Entry(
                date = item.optString("date"),
                subject = item.optString("subject"),
                topic = item.optString("topic"),
                durationMs = item.optLong("durationMs").coerceAtLeast(0L)
            )
        }.sortedByDescending { it.date }
    }.getOrDefault(emptyList())

    fun addAll(entries: List<Entry>) {
        if (entries.isEmpty()) return
        val merged = (recent().asReversed() + entries).takeLast(MAX_ENTRIES)
        val array = JSONArray()
        merged.forEach { entry ->
            array.put(JSONObject().apply {
                put("date", entry.date)
                put("subject", entry.subject)
                put("topic", entry.topic)
                put("durationMs", entry.durationMs)
            })
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    companion object {
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 300
    }
}
