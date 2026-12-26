package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Detailed subject/topic segments saved from the shared exam stopwatch. */
class StudySessionLogRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("Ders çalışma geçmişi")

    data class Entry(
        val date: String,
        val subject: String,
        val topic: String,
        val durationMs: Long
    )

    private data class StoredEntry(
        val entry: Entry,
        val operationId: String?
    )

    /** Corrupt history stays hidden from legacy read-only callers and blocks every write. */
    fun recent(): List<Entry> = runCatching { readStrict().map { it.entry }.sortedByDescending { it.date } }
        .getOrElse {
            writeGuard.markUnreadable()
            emptyList()
        }

    /**
     * Appends one logical save operation at most once.
     *
     * The operation ledger and entries are committed in the same SharedPreferences
     * transaction, so a retry after process death cannot duplicate a segment.
     * A null operationId preserves the legacy append behavior for existing callers.
     */
    fun addAll(entries: List<Entry>, operationId: String? = null): Boolean =
        synchronized(WRITE_LOCK) { addAllInternal(entries, operationId) }

    private fun addAllInternal(entries: List<Entry>, operationId: String?): Boolean {
        if (writeGuard.isBlocked) return false
        val normalizedOperationId = operationId?.trim()?.takeIf { it.isNotEmpty() }
        val existing = runCatching { readStrict() }.getOrElse {
            writeGuard.markUnreadable()
            return false
        }
        val appliedOperations = readAppliedOperations().getOrElse {
            writeGuard.markUnreadable()
            return false
        }
        if (normalizedOperationId != null && normalizedOperationId in appliedOperations) return true

        val validEntries = entries.filter { it.durationMs > 0L && it.subject.isNotBlank() }
        val appended = validEntries.map { StoredEntry(it, normalizedOperationId) }
        val merged = (existing + appended).takeLast(MAX_ENTRIES)
        val array = JSONArray()
        merged.forEach { stored ->
            val entry = stored.entry
            array.put(JSONObject().apply {
                put("date", entry.date)
                put("subject", entry.subject)
                put("topic", entry.topic)
                put("durationMs", entry.durationMs)
                stored.operationId?.let { put("operationId", it) }
            })
        }

        val nextOperations = LinkedHashSet(appliedOperations)
        if (normalizedOperationId != null) nextOperations.add(normalizedOperationId)
        val operationsJson = JSONArray().apply { nextOperations.forEach { put(it) } }.toString()
        val editor = prefs.edit()
            .putString(KEY_ENTRIES, array.toString())
            .putString(KEY_APPLIED_OPERATIONS, operationsJson)

        validEntries.forEach { entry ->
            val key = paceKey(entry.subject)
            if (prefs.getInt(key, -1) <= 0) {
                val firstTarget = ((entry.durationMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                editor.putInt(key, firstTarget)
            }
        }
        return editor.commit()
    }

    private fun readStrict(): List<StoredEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val entry = Entry(
                date = item.getString("date"),
                subject = item.getString("subject"),
                topic = item.optString("topic"),
                durationMs = item.getLong("durationMs").also { require(it >= 0L) }
            )
            StoredEntry(entry, item.optString("operationId").takeIf { it.isNotBlank() })
        }
    }

    private fun readAppliedOperations(): Result<Set<String>> = runCatching {
        val raw = prefs.getString(KEY_APPLIED_OPERATIONS, null) ?: return@runCatching emptySet()
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getString(it) }.toSet()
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
        private val WRITE_LOCK = Any()
        private const val KEY_ENTRIES = "entries"
        private const val KEY_APPLIED_OPERATIONS = "applied_operations"
        private const val MAX_ENTRIES = 300
    }
}
