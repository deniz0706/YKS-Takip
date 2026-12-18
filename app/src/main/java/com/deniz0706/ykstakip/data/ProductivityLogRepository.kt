package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Local-only focus session timestamps used for honest day/hour productivity insights. */
class ProductivityLogRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)

    data class Session(
        val date: String,
        val dayOfWeek: Int,
        val startHour: Int,
        val durationMinutes: Int,
        val questionCount: Int = 0
    )

    /** Corrupt history remains readable as empty for dashboards, but is never writable. */
    fun recent(): List<Session> = runCatching { readStrict().map { it.session } }
        .getOrDefault(emptyList())

    /**
     * Adds a focus segment once. sessionId must remain stable across retries.
     * Returns false if existing history is corrupt or the durable write fails.
     */
    fun add(
        startedAtMillis: Long,
        durationMillis: Long,
        questionCount: Int = 0,
        sessionId: String = "focus:$startedAtMillis"
    ): Boolean {
        require(sessionId.isNotBlank())
        val minutes = (durationMillis / 60_000L).toInt()
        if (minutes <= 0) return true

        val existing = runCatching { readStrict() }.getOrElse { return false }
        if (existing.any { it.sessionId == sessionId }) return true

        val calendar = Calendar.getInstance().apply { timeInMillis = startedAtMillis }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calendar.time)
        val entry = Session(
            date = date,
            dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
            startHour = calendar.get(Calendar.HOUR_OF_DAY),
            durationMinutes = minutes,
            questionCount = questionCount.coerceAtLeast(0)
        )
        val merged = (existing + StoredSession(sessionId, entry)).takeLast(MAX_SESSIONS)
        val array = JSONArray()
        merged.forEach { stored ->
            val session = stored.session
            array.put(JSONObject().apply {
                put("sessionId", stored.sessionId)
                put("date", session.date)
                put("dayOfWeek", session.dayOfWeek)
                put("startHour", session.startHour)
                put("durationMinutes", session.durationMinutes)
                put("questionCount", session.questionCount)
            })
        }
        return prefs.edit().putString(KEY_SESSIONS, array.toString()).commit()
    }

    private data class StoredSession(val sessionId: String, val session: Session)

    /** A missing key is a new installation; malformed existing data is rejected. */
    private fun readStrict(): List<StoredSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val session = Session(
                date = item.getString("date"),
                dayOfWeek = item.getInt("dayOfWeek"),
                startHour = item.getInt("startHour").also { require(it in 0..23) },
                durationMinutes = item.getInt("durationMinutes").also { require(it >= 0) },
                questionCount = item.optInt("questionCount").coerceAtLeast(0)
            )
            // Preserve legacy records without requiring a migration write.
            val legacyId = "legacy:" + index + ":" + session.date + ":" +
                session.startHour + ":" + session.durationMinutes
            StoredSession(item.optString("sessionId").ifBlank { legacyId }, session)
        }
    }

    companion object {
        private const val KEY_SESSIONS = "sessions"
        private const val MAX_SESSIONS = 1000
    }
}

/** Aggregates actual saved focus sessions; no inference from daily totals. */
object ProductivityAnalytics {
    data class Summary(
        val bestDayName: String?,
        val bestTimeRange: String?,
        val totalMinutes: Int,
        val sessionCount: Int,
        val totalQuestions: Int
    )

    fun summarize(sessions: List<ProductivityLogRepository.Session>): Summary {
        val recent = sessions.takeLast(1000)
        if (recent.isEmpty()) return Summary(null, null, 0, 0, 0)
        val days = listOf("Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi")
        val hasQuestionData = recent.any { it.questionCount > 0 }
        val score: (ProductivityLogRepository.Session) -> Int = {
            if (hasQuestionData) it.questionCount else it.durationMinutes
        }
        val bestDay = recent.groupBy { it.dayOfWeek }
            .mapValues { (_, values) -> values.sumOf(score) }
            .maxByOrNull { it.value }?.key?.takeIf { it in 1..7 }?.let { days[it - 1] }
        val bestBlock = recent.groupBy { it.startHour / 6 }
            .mapValues { (_, values) -> values.sumOf(score) }
            .maxByOrNull { it.value }?.key
        val ranges = listOf("00.00–05.59", "06.00–11.59", "12.00–17.59", "18.00–23.59")
        return Summary(
            bestDayName = bestDay,
            bestTimeRange = bestBlock?.let { ranges.getOrNull(it) },
            totalMinutes = recent.sumOf { it.durationMinutes },
            sessionCount = recent.size,
            totalQuestions = recent.sumOf { it.questionCount }
        )
    }
}
