package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Local-only focus session timestamps used for honest day/hour productivity insights. */
class ProductivityLogRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("Verimlilik geçmişi")

    data class Session(
        val date: String,
        val dayOfWeek: Int,
        val startHour: Int,
        val durationMinutes: Int,
        val questionCount: Int = 0
    )

    private fun readStrict(): List<Session> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Session(
                date = item.getString("date"),
                dayOfWeek = item.getInt("dayOfWeek").also { require(it in 1..7) },
                startHour = item.getInt("startHour").also { require(it in 0..23) },
                durationMinutes = item.getInt("durationMinutes").also { require(it >= 0) },
                questionCount = item.optInt("questionCount").also { require(it >= 0) }
            )
        }
    }

    private fun readAppliedSessions(): Set<String> {
        val raw = prefs.getString(KEY_APPLIED_SESSIONS, null) ?: return emptySet()
        val array = JSONArray(raw)
        return (0 until array.length()).map { array.getString(it) }.toSet()
    }

    fun recent(): List<Session> = runCatching { readStrict() }.getOrElse {
        writeGuard.markUnreadable()
        emptyList()
    }

    /**
     * Writes one paused timer segment once. The stable session ID is stored
     * atomically with the row so a process death between write and timer cleanup
     * cannot duplicate productivity history on the next pause.
     */
    fun add(
        startedAtMillis: Long,
        durationMillis: Long,
        questionCount: Int = 0,
        sessionId: String = "focus:$startedAtMillis"
    ): Boolean = synchronized(WRITE_LOCK) {
        addLocked(startedAtMillis, durationMillis, questionCount, sessionId)
    }

    private fun addLocked(
        startedAtMillis: Long,
        durationMillis: Long,
        questionCount: Int,
        sessionId: String
    ): Boolean {
        val minutes = (durationMillis / 60_000L).toInt()
        if (minutes <= 0) return true
        if (writeGuard.isBlocked || sessionId.isBlank()) return false
        val existing = runCatching { readStrict() }.getOrElse {
            writeGuard.markUnreadable()
            return false
        }
        val applied = runCatching { readAppliedSessions() }.getOrElse {
            writeGuard.markUnreadable()
            return false
        }
        if (sessionId in applied) return true

        val calendar = Calendar.getInstance().apply { timeInMillis = startedAtMillis }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calendar.time)
        val entry = Session(
            date = date,
            dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
            startHour = calendar.get(Calendar.HOUR_OF_DAY),
            durationMinutes = minutes,
            questionCount = questionCount.coerceAtLeast(0)
        )
        val merged = (existing + entry).takeLast(MAX_SESSIONS)
        val sessionsJson = JSONArray().apply {
            merged.forEach { session ->
                put(JSONObject().apply {
                    put("date", session.date)
                    put("dayOfWeek", session.dayOfWeek)
                    put("startHour", session.startHour)
                    put("durationMinutes", session.durationMinutes)
                    put("questionCount", session.questionCount)
                })
            }
        }.toString()
        val nextApplied = (applied + sessionId).toList()
        val appliedJson = JSONArray().apply { nextApplied.forEach { put(it) } }.toString()
        return prefs.edit()
            .putString(KEY_SESSIONS, sessionsJson)
            .putString(KEY_APPLIED_SESSIONS, appliedJson)
            .commit()
    }

    companion object {
        private val WRITE_LOCK = Any()
        private const val KEY_SESSIONS = "sessions"
        private const val KEY_APPLIED_SESSIONS = "applied_session_ids"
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
