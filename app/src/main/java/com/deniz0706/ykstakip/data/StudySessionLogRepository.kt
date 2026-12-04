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
        val editor = prefs.edit().putString(KEY_ENTRIES, array.toString())
        entries.forEach { entry ->
            val key = paceKey(entry.subject)
            if (prefs.getInt(key, -1) <= 0) {
                val firstTarget = ((entry.durationMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                editor.putInt(key, firstTarget)
            }
        }
        editor.apply()
    }

    fun targetMinutes(subject: String): Int? =
        prefs.getInt(paceKey(subject), -1).takeIf { it > 0 }

    /** Advance one deliberate stage; the floor is one minute. */
    fun reduceTarget(subject: String, stepMinutes: Int = 5): Int? {
        require(stepMinutes > 0)
        val current = targetMinutes(subject) ?: return null
        val next = (current - stepMinutes).coerceAtLeast(1)
        if (next == current) return current
        prefs.edit().putInt(paceKey(subject), next).apply()
        return next
    }

    private fun paceKey(subject: String) = "pace_target:$subject"

    companion object {
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 300
    }
}
