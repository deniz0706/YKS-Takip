package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.domain.model.StudyDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Persisted focus timer. Elapsed time survives navigation, process death and app restarts. */
class FocusSessionRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
    private val studyRepository = StudyRepository(context.applicationContext)
    private val productivityLogRepository = ProductivityLogRepository(context.applicationContext)

    data class Snapshot(
        val durationMinutes: Int,
        val elapsedMs: Long,
        val running: Boolean,
        val stopwatch: Boolean = false
    ) {
        val totalMs: Long get() = durationMinutes * 60_000L
        val remainingMs: Long get() = (totalMs - elapsedMs).coerceAtLeast(0L)
        val completed: Boolean get() = !stopwatch && elapsedMs >= totalMs
        val limitReached: Boolean get() = stopwatch && elapsedMs >= MAX_STOPWATCH_MS
        val savedMinutes: Int get() = (elapsedMs / 60_000L).toInt()
    }

    companion object {
        const val MAX_MINUTES = 1440
        const val MAX_STOPWATCH_MS = MAX_MINUTES * 60_000L
        private const val KEY_PENDING_SEGMENT_ID = "pending_productivity_segment_id"
        private const val KEY_PENDING_STARTED_AT = "pending_productivity_started_at"
        private const val KEY_PENDING_DURATION = "pending_productivity_duration"
        private const val KEY_PENDING_QUESTIONS = "pending_productivity_questions"
    }

    private fun targetMinutes(): Int = prefs.getInt("duration", 25).coerceIn(1, MAX_MINUTES)
    private fun accumulated(): Long = prefs.getLong("accumulated", 0L).coerceAtLeast(0L)
    private fun startTime(): Long = prefs.getLong("started_at", 0L)

    /** Keep prior countdown sessions compatible; stopwatch has no chosen target. */
    fun snapshot(): Snapshot {
        val target = targetMinutes()
        val stopwatch = prefs.getBoolean("stopwatch_mode", false)
        val at = startTime()
        val running = at > 0L
        val limit = if (stopwatch) MAX_STOPWATCH_MS else target * 60_000L
        val elapsed = FocusTimerMath.elapsed(
            accumulated(), at, System.currentTimeMillis(), stopwatch, target
        )
        return Snapshot(target, elapsed, running && elapsed < limit, stopwatch)
    }

    fun chooseDuration(minutes: Int): Snapshot {
        require(minutes in 1..MAX_MINUTES)
        val state = snapshot()
        require(!state.running && state.elapsedMs == 0L) { "Önce mevcut seansı kaydet veya sıfırla." }
        prefs.edit().putBoolean("stopwatch_mode", false)
            .putInt("duration", minutes).putLong("accumulated", 0L)
            .remove("started_at").apply()
        return snapshot()
    }

    fun chooseStopwatch(): Snapshot {
        val state = snapshot()
        require(!state.running && state.elapsedMs == 0L) { "Önce mevcut seansı kaydet veya sıfırla." }
        prefs.edit().putBoolean("stopwatch_mode", true)
            .putLong("accumulated", 0L).remove("started_at").apply()
        return snapshot()
    }

    private fun currentDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun questionsFor(date: String): Int =
        studyRepository.get(date)?.questionCount?.coerceAtLeast(0) ?: 0

    fun start(): Snapshot {
        // Retry the durable outbox before opening a new segment. A corrupt ledger
        // must block new work rather than silently dropping the previous session.
        val pendingFlushed = flushPendingProductivitySegment()
        val state = snapshot()
        if (pendingFlushed && prefs.getString(KEY_PENDING_SEGMENT_ID, null) == null &&
            !state.running && !state.completed && !state.limitReached) {
            val now = System.currentTimeMillis()
            val date = currentDateKey()
            prefs.edit()
                .putLong("started_at", now)
                .putString("segment_id", UUID.randomUUID().toString())
                .putString("segment_date", date)
                .putInt("questions_at_start", questionsFor(date))
                .apply()
        }
        return snapshot()
    }

    fun pause(): Snapshot {
        val state = snapshot()
        if (prefs.getString(KEY_PENDING_SEGMENT_ID, null) == null) {
            val startedAt = startTime()
            val now = System.currentTimeMillis()
            if (startedAt > 0L && now > startedAt) {
                val date = prefs.getString("segment_date", currentDateKey()) ?: currentDateKey()
                val before = prefs.getInt("questions_at_start", questionsFor(date))
                val solvedDuringSession = (questionsFor(date) - before).coerceAtLeast(0)
                // Match the timer's capped elapsed time; do not log wall-clock time
                // beyond a countdown target or the 24-hour stopwatch limit.
                val duration = (state.elapsedMs - accumulated()).coerceAtLeast(0L)
                val pendingSaved = prefs.edit()
                    .putLong(KEY_PENDING_STARTED_AT, startedAt)
                    .putLong(KEY_PENDING_DURATION, duration)
                    .putInt(KEY_PENDING_QUESTIONS, solvedDuringSession)
                    .putString(KEY_PENDING_SEGMENT_ID,
                        prefs.getString("segment_id", null) ?: "focus:$startedAt")
                    .putLong("accumulated", state.elapsedMs)
                    .remove("started_at")
                    .remove("segment_id")
                    .remove("segment_date")
                    .remove("questions_at_start")
                    .commit()
                if (!pendingSaved) return snapshot()
            } else {
                prefs.edit().putLong("accumulated", state.elapsedMs)
                    .remove("started_at").remove("segment_id")
                    .remove("segment_date").remove("questions_at_start").commit()
            }
        }
        flushPendingProductivitySegment()
        return snapshot()
    }

    private fun flushPendingProductivitySegment(): Boolean {
        val sessionId = prefs.getString(KEY_PENDING_SEGMENT_ID, null) ?: return true
        val startedAt = prefs.getLong(KEY_PENDING_STARTED_AT, 0L)
        val duration = prefs.getLong(KEY_PENDING_DURATION, 0L)
        val questions = prefs.getInt(KEY_PENDING_QUESTIONS, 0)
        val saved = productivityLogRepository.add(
            startedAtMillis = startedAt,
            durationMillis = duration,
            questionCount = questions,
            sessionId = sessionId
        )
        if (!saved) return false
        return prefs.edit()
            .remove(KEY_PENDING_SEGMENT_ID)
            .remove(KEY_PENDING_STARTED_AT)
            .remove(KEY_PENDING_DURATION)
            .remove(KEY_PENDING_QUESTIONS)
            .commit()
    }

    fun discard(): Snapshot {
        // Explicit reset discards both the active timer and any failed productivity
        // outbox item, otherwise a stale pending ID would permanently block start().
        prefs.edit()
            .putLong("accumulated", 0L)
            .remove("started_at")
            .remove("segment_id")
            .remove("segment_date")
            .remove("questions_at_start")
            // Keep an already-paused outbox record until it can be written safely.
            .commit()
        return snapshot()
    }

    /** Restore a legacy exam session into the single shared study timer. */
    fun restoreSession(durationMinutes: Int, elapsedMs: Long, running: Boolean, stopwatch: Boolean = false): Snapshot {
        require(durationMinutes in 1..MAX_MINUTES)
        val safeElapsed = elapsedMs.coerceIn(0L, MAX_STOPWATCH_MS)
        prefs.edit().putInt("duration", durationMinutes)
            .putBoolean("stopwatch_mode", stopwatch)
            .putLong("accumulated", safeElapsed)
            .apply {
                if (running && (stopwatch || safeElapsed < durationMinutes * 60_000L)) {
                    val now = System.currentTimeMillis()
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
                    putLong("started_at", now)
                    putString("segment_id", UUID.randomUUID().toString())
                    putString("segment_date", date)
                    putInt("questions_at_start", questionsFor(date))
                } else {
                    remove("started_at")
                    remove("segment_id")
                    remove("segment_date")
                    remove("questions_at_start")
                }
            }.commit()
        return snapshot()
    }

    fun addManualMinutes(minutes: Int): SaveResult {
        if (minutes <= 0) return SaveResult.NoTime
        if (minutes > MAX_MINUTES) return SaveResult.DailyLimit
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val previous = studyRepository.get(date)
        val merged = StudyTimeAddition.add(previous, date, minutes) ?: return SaveResult.DailyLimit
        studyRepository.save(merged)
        return SaveResult.Saved(minutes, 0)
    }

    sealed class SaveResult {
        data class Saved(val loggedMinutes: Int, val carriedSeconds: Int) : SaveResult()
        object NoTime : SaveResult()
        object DailyLimit : SaveResult()
        object JournalError : SaveResult()
    }

    /**
     * Paused sessions can be saved even before a full minute has elapsed.
     * The journal stores whole minutes, so remaining seconds are carried into
     * the next session saved on the SAME day rather than rounded away or inflated.
     * A successful save clears the session; failed saves leave its time intact.
     */
    fun saveToToday(): SaveResult {
        val session = pause()
        if (startTime() > 0L || prefs.getString(KEY_PENDING_SEGMENT_ID, null) != null) {
            return SaveResult.JournalError
        }
        if (session.elapsedMs <= 0L) return SaveResult.NoTime
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val remainder = if (prefs.getString("carry_date", null) == date) {
            prefs.getLong("carry_ms", 0L).coerceIn(0L, 59_999L)
        } else 0L
        val breakdown = FocusSessionSaveMath.split(session.elapsedMs, remainder)
        val wholeMinutes = breakdown.loggedMinutes
        val remainingMs = breakdown.remainingMs
        val previous = studyRepository.get(date) ?: StudyDay(date, 0, 0)
        if (!FocusSessionSaveMath.fitsDailyLimit(previous.studyMinutes, wholeMinutes)) {
            return SaveResult.DailyLimit
        }
        if (wholeMinutes > 0) {
            studyRepository.save(previous.copy(
                studyMinutes = previous.studyMinutes + wholeMinutes
            ))
        }
        prefs.edit()
            .putString("carry_date", date)
            .putLong("carry_ms", remainingMs)
            .putLong("accumulated", 0L)
            .remove("started_at")
            .apply()
        return SaveResult.Saved(wholeMinutes, (remainingMs / 1000L).toInt())
    }
}
