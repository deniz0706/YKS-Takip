package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.deniz0706.ykstakip.util.ExamSessionMath

/**
 * Exam-mode adapter over the ONE FocusSessionRepository timer.
 * Exam metadata/splits remain separate, but elapsed/running state is shared
 * and every mode can save into the daily study journal.
 */
class ExamSessionRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
    private val timer = FocusSessionRepository(app)
    private val studyLogs = StudySessionLogRepository(app)
    private val learning = LearningRepository(app)

    data class Split(val label: String, val elapsedMs: Long)
    data class State(
        val examType: String,
        val durationMinutes: Int,
        val elapsedMs: Long,
        val running: Boolean,
        val splits: List<Split>
    ) {
        val remainingMs: Long get() = (durationMinutes * 60_000L - elapsedMs).coerceAtLeast(0L)
        val finished: Boolean get() = elapsedMs >= durationMinutes * 60_000L
    }

    init { migrateLegacyTimerOnce() }

    private fun migrateLegacyTimerOnce() {
        val alreadyMigrated = prefs.getBoolean("shared_timer_migrated", false)
        val oldElapsed = prefs.getLong("elapsed", 0L)
        val oldStarted = prefs.getLong("started_at", 0L)
        val oldDuration = prefs.getInt("duration", ExamSessionMath.TYT_MINUTES)
        val focus = timer.snapshot()
        when (val decision = LegacyExamTimerMigration.decide(
            alreadyMigrated = alreadyMigrated,
            oldElapsedMs = oldElapsed,
            oldStartedAtMs = oldStarted,
            oldDurationMinutes = oldDuration,
            nowMs = System.currentTimeMillis(),
            focusElapsedMs = focus.elapsedMs,
            focusRunning = focus.running
        )) {
            LegacyExamTimerMigration.Decision.AlreadyMigrated,
            LegacyExamTimerMigration.Decision.WaitForFocusSession -> return
            LegacyExamTimerMigration.Decision.NoLegacySession ->
                prefs.edit().putBoolean("shared_timer_migrated", true).commit()
            is LegacyExamTimerMigration.Decision.Restore -> {
                timer.restoreSession(decision.durationMinutes, decision.elapsedMs, decision.running)
                prefs.edit().putBoolean("shared_timer_migrated", true).commit()
            }
        }
    }

    private fun examType() = prefs.getString("exam_type", "TYT") ?: "TYT"
    private fun duration() = prefs.getInt("duration", if (examType() == "BRANŞ") 60 else ExamSessionMath.defaultDurationMinutes(examType()))
        .coerceIn(ExamSessionMath.MIN_DURATION_MINUTES, ExamSessionMath.MAX_DURATION_MINUTES)

    fun snapshot(): State {
        migrateLegacyTimerOnce()
        val shared = timer.snapshot()
        return State(examType(), duration(), shared.elapsedMs, shared.running, readSplits())
    }

    fun configure(type: String, customMinutes: Int? = null): State {
        require(type in setOf("TYT", "AYT", "BRANŞ"))
        val minutes = customMinutes ?: if (type == "BRANŞ") 60 else ExamSessionMath.defaultDurationMinutes(type)
        require(minutes in ExamSessionMath.MIN_DURATION_MINUTES..ExamSessionMath.MAX_DURATION_MINUTES)
        val current = snapshot()
        require(!current.running && current.elapsedMs == 0L) { "Önce açık oturumu sıfırla." }
        timer.chooseDuration(minutes)
        prefs.edit().putString("exam_type", type).putInt("duration", minutes)
            .putString("splits", "[]").apply()
        return snapshot()
    }

    fun start(): State {
        if (readSplits().isEmpty()) recordSplit("Genel Çalışma")
        timer.start()
        return snapshot()
    }
    fun pause(): State { timer.pause(); return snapshot() }
    fun reset(): State {
        timer.discard()
        prefs.edit().putString("splits", "[]").putString("wrong_outcomes", "{}").apply()
        return snapshot()
    }

    fun saveToToday(): FocusSessionRepository.SaveResult {
        val elapsedBeforeSave = timer.snapshot().elapsedMs
        val markers = readSplits().sortedBy { it.elapsedMs }
        val segments = mutableListOf<Pair<String, Long>>()
        var activeLabel: String? = null
        var cursor = 0L
        markers.forEach { marker ->
            if (activeLabel == null || marker.elapsedMs <= cursor) {
                activeLabel = marker.label
                cursor = marker.elapsedMs.coerceAtLeast(cursor)
            } else {
                segments.add(activeLabel!! to (marker.elapsedMs - cursor))
                activeLabel = marker.label
                cursor = marker.elapsedMs
            }
        }
        if (activeLabel != null && elapsedBeforeSave > cursor) {
            segments.add(activeLabel!! to (elapsedBeforeSave - cursor))
        }

        val result = timer.saveToToday()
        if (result is FocusSessionRepository.SaveResult.Saved) {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            studyLogs.addAll(segments.mapNotNull { (label, durationMs) ->
                if (durationMs <= 0L) null else {
                    val parts = label.split(" · ", limit = 2)
                    StudySessionLogRepository.Entry(
                        date = date,
                        subject = parts.first().trim(),
                        topic = parts.getOrNull(1)?.trim().orEmpty(),
                        durationMs = durationMs
                    )
                }
            })
            val activeSubjects = segments.filter { it.second > 0L }
                .map { it.first.substringBefore(" · ").trim() }.toSet()
            val activeScope = prefs.getString("wrong_outcome_scope", "").orEmpty()
            val wrongIds = readWrongOutcomeIds().filter { (key, _) ->
                key.startsWith("$activeScope|") && key.substringAfterLast("|") in activeSubjects
            }.values.flatten().toSet()
            wrongIds.forEach(learning::markWrong)
            prefs.edit().putString("splits", "[]").putString("wrong_outcomes", "{}").apply()
        }
        return result
    }

    fun wrongOutcomeScope(): String =
        prefs.getString("wrong_outcome_scope", "TYT|SAYISAL") ?: "TYT|SAYISAL"

    fun setWrongOutcomeScope(scope: String) {
        prefs.edit().putString("wrong_outcome_scope", scope).apply()
    }

    fun wrongOutcomeIds(subject: String): Set<String> = readWrongOutcomeIds()[subject].orEmpty()

    fun setWrongOutcomeIds(subject: String, ids: Set<String>) {
        require(subject.isNotBlank())
        val all = readWrongOutcomeIds().toMutableMap()
        if (ids.isEmpty()) all.remove(subject) else all[subject] = ids
        val json = JSONObject()
        all.forEach { (key, values) -> json.put(key, JSONArray(values.toList())) }
        prefs.edit().putString("wrong_outcomes", json.toString()).apply()
    }

    private fun readWrongOutcomeIds(): Map<String, Set<String>> = try {
        val json = JSONObject(prefs.getString("wrong_outcomes", "{}") ?: "{}")
        val result = mutableMapOf<String, Set<String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val array = json.optJSONArray(key) ?: JSONArray()
            result[key] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        result
    } catch (_: Exception) { emptyMap() }

    fun recordSplit(label: String): State {
        require(label.isNotBlank())
        val state = snapshot()
        val entries = state.splits.toMutableList()
        entries.add(Split(label.trim().take(40), state.elapsedMs))
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("label", it.label).put("elapsedMs", it.elapsedMs)) }
        prefs.edit().putString("splits", array.toString()).apply()
        return snapshot()
    }

    private fun readSplits(): List<Split> = try {
        val array = JSONArray(prefs.getString("splits", "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Split(item.optString("label", "Ders"), item.optLong("elapsedMs", 0L).coerceAtLeast(0L))
        }
    } catch (_: Exception) { emptyList() }
}
