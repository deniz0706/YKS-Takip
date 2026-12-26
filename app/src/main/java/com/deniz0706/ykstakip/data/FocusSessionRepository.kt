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
        private val sessionLock = Any()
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

    fun hasActiveSegment(): Boolean = startTime() > 0L

    /** A daily-limit partial save must be retried before this timer can be reused. */
    fun hasPendingDailySaveOperation(): Boolean = prefs.contains("save_operation_id")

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

    fun chooseDuration(minutes: Int): Snapshot = synchronized(sessionLock) {
        require(minutes in 1..MAX_MINUTES)
        check(!hasPendingDailySaveOperation()) { "Bekleyen günlük kayıt tamamlanmadan sayaç değiştirilemez." }
        val state = snapshot()
        require(!state.running && state.elapsedMs == 0L) { "Önce mevcut seansı kaydet veya sıfırla." }
        prefs.edit().putBoolean("stopwatch_mode", false)
            .putInt("duration", minutes).putLong("accumulated", 0L)
            .remove("started_at").apply()
        return snapshot()
    }

    fun chooseStopwatch(): Snapshot = synchronized(sessionLock) {
        check(!hasPendingDailySaveOperation()) { "Bekleyen günlük kayıt tamamlanmadan sayaç değiştirilemez." }
        val state = snapshot()
        require(!state.running && state.elapsedMs == 0L) { "Önce mevcut seansı kaydet veya sıfırla." }
        prefs.edit().putBoolean("stopwatch_mode", true)
            .putLong("accumulated", 0L).remove("started_at").apply()
        return snapshot()
    }

    private fun currentDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun questionsFor(date: String): Int =
        studyRepository.get(date)?.questionCount?.coerceAtLeast(0) ?: 0

    internal enum class Command { Start, Pause, Resume }

    /** A repeated button press cannot toggle state or replace an active countdown. */
    internal fun controlStopwatch(command: Command) = synchronized(sessionLock) {
        val state = snapshot()
        if (hasPendingDailySaveOperation() || prefs.contains(KEY_PENDING_SEGMENT_ID)) return@synchronized
        when (command) {
            Command.Start -> if (!hasActiveSegment() && state.elapsedMs == 0L) {
                chooseStopwatch()
                start()
            }
            Command.Resume -> if (state.stopwatch && !state.running && state.elapsedMs > 0L && !state.limitReached) start()
            Command.Pause -> if (state.stopwatch && state.running) pause()
        }
        Unit
    }

    fun start(): Snapshot = synchronized(sessionLock) {
        // Flush a durable productivity outbox before allowing another segment.
        // A corrupt/unwritable history must never silently discard the previous one.
        val pendingFlushed = flushPendingProductivitySegment()
        val state = snapshot()
        if (pendingFlushed && !hasPendingDailySaveOperation() &&
            prefs.getString(KEY_PENDING_SEGMENT_ID, null) == null &&
            !state.running && !state.completed && !state.limitReached) {
            val now = System.currentTimeMillis()
            val date = currentDateKey()
            check(prefs.edit()
                .putLong("started_at", now)
                .putString("segment_date", date)
                .putInt("questions_at_start", questionsFor(date))
                .putString("segment_id", UUID.randomUUID().toString())
                .commit()) { "Çalışma oturumu başlatılamadı." }
        }
        return snapshot()
    }

    fun pause(): Snapshot = synchronized(sessionLock) {
        val state = snapshot()
        if (prefs.getString(KEY_PENDING_SEGMENT_ID, null) == null) {
            val startedAt = startTime()
            val now = System.currentTimeMillis()
            if (startedAt > 0L && now > startedAt) {
                val date = prefs.getString("segment_date", currentDateKey()) ?: currentDateKey()
                val before = prefs.getInt("questions_at_start", questionsFor(date))
                val solvedDuringSession = (questionsFor(date) - before).coerceAtLeast(0)
                val segmentDuration = (state.elapsedMs - accumulated()).coerceAtLeast(0L)
                val sessionId = prefs.getString("segment_id", null) ?: "focus:$startedAt"
                // Persist the complete productivity event before clearing active timer state.
                val pendingSaved = prefs.edit()
                    .putLong(KEY_PENDING_STARTED_AT, startedAt)
                    .putLong(KEY_PENDING_DURATION, segmentDuration)
                    .putInt(KEY_PENDING_QUESTIONS, solvedDuringSession)
                    .putString(KEY_PENDING_SEGMENT_ID, sessionId)
                    .putLong("accumulated", state.elapsedMs)
                    .remove("started_at")
                    .remove("segment_date")
                    .remove("questions_at_start")
                    .remove("segment_id")
                    .commit()
                if (!pendingSaved) return snapshot()
            } else {
                if (!prefs.edit().putLong("accumulated", state.elapsedMs)
                    .remove("started_at").remove("segment_date")
                    .remove("questions_at_start").remove("segment_id").commit()) return snapshot()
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

    fun discard(): Snapshot = synchronized(sessionLock) {
        check(!hasPendingDailySaveOperation()) {
            "Bekleyen günlük kayıt tamamlanmadan seans sıfırlanamaz."
        }
        // Discard the visible timer, never an already-paused productivity outbox.
        prefs.edit().putLong("accumulated", 0L)
            .remove("started_at").remove("segment_date").remove("questions_at_start")
            .remove("segment_id")
            .commit()
        return snapshot()
    }

    /** Restore a legacy exam session into the single shared study timer. */
    fun restoreSession(durationMinutes: Int, elapsedMs: Long, running: Boolean, stopwatch: Boolean = false): Snapshot = synchronized(sessionLock) {
        require(durationMinutes in 1..MAX_MINUTES)
        if (hasPendingDailySaveOperation() ||
            prefs.getString(KEY_PENDING_SEGMENT_ID, null) != null) return snapshot()
        val safeElapsed = elapsedMs.coerceIn(0L, MAX_STOPWATCH_MS)
        prefs.edit().putInt("duration", durationMinutes)
            .putBoolean("stopwatch_mode", stopwatch)
            .putLong("accumulated", safeElapsed)
            .apply {
                if (running && (stopwatch || safeElapsed < durationMinutes * 60_000L)) {
                    val now = System.currentTimeMillis()
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
                    putLong("started_at", now)
                    putString("segment_date", date)
                    putInt("questions_at_start", questionsFor(date))
                    putString("segment_id", prefs.getString("segment_id", null) ?: UUID.randomUUID().toString())
                } else {
                    remove("started_at")
                    remove("segment_date")
                    remove("questions_at_start")
                    remove("segment_id")
                }
            }.commit()
        return snapshot()
    }

    fun addManualMinutes(minutes: Int): SaveResult {
        if (minutes <= 0) return SaveResult.NoTime
        if (minutes > MAX_MINUTES) return SaveResult.DailyLimit
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val previous = studyRepository.get(date)
        if (studyRepository.hasUnreadableLegacyData()) return SaveResult.JournalError
        val merged = StudyTimeAddition.add(previous, date, minutes) ?: return SaveResult.DailyLimit
        return runCatching {
            studyRepository.save(merged)
            SaveResult.Saved(minutes, 0)
        }.getOrElse { SaveResult.JournalError }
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
    private fun ensureSaveOperationId(requestedId: String?, requestedDate: String?): String? {
        val existing = prefs.getString("save_operation_id", null)
        if (prefs.contains("save_operation_id") && existing.isNullOrBlank()) return null
        if (!existing.isNullOrBlank()) {
            if (requestedId != null && requestedId != existing) return null
            return existing
        }
        val id = requestedId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val date = requestedDate?.takeIf { it.isNotBlank() } ?: currentDateKey()
        val saved = prefs.edit().putString("save_operation_id", id)
            .putString("save_operation_date", date).commit()
        return id.takeIf { saved }
    }

    fun saveToToday(questionCount: Int = 0, operationId: String? = null, operationDate: String? = null): SaveResult = synchronized(sessionLock) {
        // An empty tap is not a new operation. Existing operations still need replay.
        if (operationId == null && !hasPendingDailySaveOperation() && questionCount <= 0 &&
            !hasActiveSegment() && accumulated() == 0L && !prefs.contains(KEY_PENDING_SEGMENT_ID)
        ) return SaveResult.NoTime
        val stableOperationId = ensureSaveOperationId(operationId, operationDate)
            ?: return SaveResult.JournalError
        // Keep the original operation identity across process death. If a daily
        // limit blocked time on a prior day, retry the still-pending time today.
        val storedDate = prefs.getString("save_operation_date", currentDateKey()) ?: currentDateKey()
        val today = currentDateKey()
        val date = if (today != storedDate) today else storedDate
        if (date != storedDate) {
            check(prefs.edit().putString("save_operation_date", date).commit()) {
                "Oturum kayıt tarihi güncellenemedi."
            }
        }
        val session = pause()
        if (startTime() > 0L || prefs.getString(KEY_PENDING_SEGMENT_ID, null) != null) {
            return SaveResult.JournalError
        }
        if (studyRepository.hasUnreadableLegacyData()) return SaveResult.JournalError

        val questions = questionCount.coerceAtLeast(0)
        val operationAlreadyApplied = studyRepository.sessionAppliedDate(stableOperationId) != null
        if (session.elapsedMs <= 0L && questions == 0 && !operationAlreadyApplied) {
            return SaveResult.NoTime
        }

        val remainder = if (prefs.getString("carry_date", null) == date) {
            prefs.getLong("carry_ms", 0L).coerceIn(0L, 59_999L)
        } else 0L
        val breakdown = FocusSessionSaveMath.split(session.elapsedMs, remainder)
        val wholeMinutes = breakdown.loggedMinutes
        val remainingMs = breakdown.remainingMs
        // Persist the carry result before the journal transaction. A retry after
        // process death reuses this exact value rather than recalculating it.
        val carrySaved = prefs.edit()
            .putString("save_operation_carry_date", date)
            .putLong("save_operation_carry_ms", remainingMs)
            .commit()
        if (!carrySaved) return SaveResult.JournalError

        return when (studyRepository.applySession(date, questions, wholeMinutes, stableOperationId)) {
            StudyRepository.SessionApplyResult.JournalError -> SaveResult.JournalError
            StudyRepository.SessionApplyResult.DailyLimit -> SaveResult.DailyLimit
            StudyRepository.SessionApplyResult.Saved,
            StudyRepository.SessionApplyResult.AlreadyApplied -> {
                val carryDate = prefs.getString("save_operation_carry_date", date) ?: date
                val carryMs = prefs.getLong("save_operation_carry_ms", remainingMs)
                val cleared = prefs.edit()
                    .putString("carry_date", carryDate)
                    .putLong("carry_ms", carryMs)
                    .putLong("accumulated", 0L)
                    .remove("started_at")
                    .remove("segment_date")
                    .remove("questions_at_start")
                    .remove("save_operation_id")
                    .remove("save_operation_date")
                    .remove("save_operation_carry_date")
                    .remove("save_operation_carry_ms")
                    .commit()
                if (!cleared) SaveResult.JournalError
                else SaveResult.Saved(wholeMinutes, (carryMs / 1000L).toInt())
            }
        }
    }
}
