package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.time.LocalDate
import com.deniz0706.ykstakip.util.ExamSessionMath
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.data.repository.SqlExamRepository
import kotlinx.coroutines.CancellationException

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
    data class BranchSummary(val correct: List<LearningOutcome>, val wrong: List<LearningOutcome>)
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
        check(!hasPendingSave()) { "Önce bekleyen sınav kaydını tamamla." }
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
        check(!hasPendingSave()) { "Önce bekleyen sınav kaydını tamamla." }
        if (readSplits().isEmpty()) recordSplit("Genel Çalışma")
        timer.start()
        return snapshot()
    }
    fun pause(): State { timer.pause(); return snapshot() }
    fun hasPendingSave(): Boolean = prefs.contains(KEY_PENDING_EXAM_SAVE)

    fun reset(): State {
        check(!hasPendingSave()) { "Bekleyen sınav kaydı tamamlanmadan seans sıfırlanamaz." }
        timer.discard()
        prefs.edit().putString("splits", "[]").putString("wrong_outcomes", "{}")
            .putString("wrong_outcome_reasons", "{}").putString("correct_outcomes", "{}").apply()
        return snapshot()
    }

    private data class PendingExamSave(
        val operationId: String,
        val date: String,
        val questionCount: Int,
        val segments: List<StudySessionLogRepository.Entry>,
        val wrongReasons: Map<String, String>,
        val exam: Exam?
    )

    private fun createPendingExamSave(questionCount: Int, exam: Exam? = null): PendingExamSave {
        check(!timer.hasPendingDailySaveOperation()) {
            "Önce bekleyen günlük çalışma kaydını tamamla."
        }
        // Freeze the timer and durably record its productivity segment before
        // snapshotting the outbox, so a retry cannot add time absent from splits.
        timer.pause()
        check(!timer.hasActiveSegment()) { "Verimlilik kaydı tamamlanamadı; seans açık bırakıldı." }
        val elapsedBeforeSave = timer.snapshot().elapsedMs
        val markers = readSplitsStrict().sortedBy { it.elapsedMs }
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

        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val activeSubjects = segments.filter { it.second > 0L }
            .map { it.first.substringBefore(" · ").trim() }.toSet()
        val activeScope = prefs.getString("wrong_outcome_scope", "").orEmpty()
        val selectedByKey = readWrongOutcomeIdsStrict().filter { (key, _) ->
            key.startsWith("$activeScope|") && key.substringAfterLast("|") in activeSubjects
        }
        val reasonsByKey = readWrongOutcomeReasonsStrict()
        readCorrectOutcomeIdsStrict() // This store is cleared only after the whole save commits.
        val wrongReasons = linkedMapOf<String, String>()
        selectedByKey.forEach { (key, ids) ->
            ids.forEach { id -> wrongReasons[id] = reasonsByKey[key]?.get(id) ?: "BILGI" }
        }

        val pending = PendingExamSave(
            operationId = UUID.randomUUID().toString(),
            date = date,
            questionCount = questionCount.coerceAtLeast(0),
            segments = segments.mapNotNull { (label, durationMs) ->
                if (durationMs <= 0L) null else {
                    val parts = label.split(" · ", limit = 2)
                    StudySessionLogRepository.Entry(
                        date = date,
                        subject = parts.first().trim(),
                        topic = parts.getOrNull(1)?.trim().orEmpty(),
                        durationMs = durationMs
                    )
                }
            },
            wrongReasons = wrongReasons,
            exam = exam
        )
        check(writePendingExamSave(pending)) { "Sınav kayıt işlemi saklanamadı." }
        return pending
    }

    private fun writePendingExamSave(pending: PendingExamSave): Boolean {
        val segments = JSONArray().apply {
            pending.segments.forEach { entry ->
                put(JSONObject().put("date", entry.date).put("subject", entry.subject)
                    .put("topic", entry.topic).put("durationMs", entry.durationMs))
            }
        }
        val reasons = JSONObject().apply {
            pending.wrongReasons.forEach { (id, reason) -> put(id, reason) }
        }
        val payload = JSONObject()
            .put("operationId", pending.operationId)
            .put("date", pending.date)
            .put("questionCount", pending.questionCount)
            .put("segments", segments)
            .put("wrongReasons", reasons)
        pending.exam?.let { payload.put("exam", it.toJson()) }
        return prefs.edit().putString(KEY_PENDING_EXAM_SAVE, payload.toString()).commit()
    }

    private fun readPendingExamSave(): PendingExamSave? {
        val raw = prefs.getString(KEY_PENDING_EXAM_SAVE, null) ?: return null
        return runCatching {
            val payload = JSONObject(raw)
            val segmentsJson = payload.getJSONArray("segments")
            val date = payload.getString("date").also { LocalDate.parse(it) }
            val segments = (0 until segmentsJson.length()).map { index ->
                val item = segmentsJson.getJSONObject(index)
                StudySessionLogRepository.Entry(
                    date = item.getString("date").also { require(it == date) },
                    subject = item.getString("subject").also { require(it.isNotBlank()) },
                    topic = item.optString("topic"),
                    durationMs = item.getLong("durationMs").also { require(it > 0L) }
                )
            }
            val reasonsJson = payload.getJSONObject("wrongReasons")
            val reasons = linkedMapOf<String, String>()
            val keys = reasonsJson.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val reason = reasonsJson.getString(id)
                require(reason == "BILGI" || reason == "DIKKAT")
                require(id.isNotBlank())
                reasons[id] = reason
            }
            val questionCount = payload.getInt("questionCount").also { require(it >= 0) }
            val exam = payload.optJSONObject("exam")?.let {
                Exam.fromJson(it).also { savedExam ->
                    require(savedExam.id > 0L)
                    require(savedExam.totalQuestions == questionCount)
                }
            }
            PendingExamSave(
                operationId = payload.getString("operationId").also { require(it.isNotBlank()) },
                date = date,
                questionCount = questionCount,
                segments = segments,
                wrongReasons = reasons,
                exam = exam
            )
        }.getOrNull()
    }

    private data class PendingSaveLookup(
        val pending: PendingExamSave? = null,
        val alreadyCompleted: Boolean = false
    )

    private fun readCompletedExamIdsStrict(): Set<Long>? = runCatching {
        val raw = prefs.getString(KEY_COMPLETED_EXAM_SAVE_IDS, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getLong(it).also { id -> require(id > 0L) } }.toSet()
    }.getOrNull()

    private fun getOrCreatePendingExamSave(questionCount: Int, exam: Exam? = null): PendingSaveLookup =
        synchronized(OUTBOX_WRITE_LOCK) {
            val completedIds = readCompletedExamIdsStrict() ?: return@synchronized PendingSaveLookup()
            if (exam != null && exam.id in completedIds) {
                return@synchronized PendingSaveLookup(alreadyCompleted = true)
            }
            val pending = if (prefs.contains(KEY_PENDING_EXAM_SAVE)) {
                readPendingExamSave()
            } else {
                runCatching { createPendingExamSave(questionCount, exam) }.getOrNull()
            }
            PendingSaveLookup(pending = pending)
        }

    fun saveToToday(questionCount: Int = 0): FocusSessionRepository.SaveResult {
        val pending = getOrCreatePendingExamSave(questionCount).pending
            ?: return FocusSessionRepository.SaveResult.JournalError
        return applyPendingSave(pending)
    }

    /**
     * Persist the complete exam intent before touching SQLDelight. If the process
     * dies after the SQL transaction, resumePendingSave() upserts the same exam ID
     * before replaying the journal stages.
     */
    suspend fun saveExamAndJournal(exam: Exam): FocusSessionRepository.SaveResult {
        val lookup = getOrCreatePendingExamSave(exam.totalQuestions, exam)
        if (lookup.alreadyCompleted) return FocusSessionRepository.SaveResult.Saved(0, 0)
        val pending = lookup.pending ?: return FocusSessionRepository.SaveResult.JournalError
        val frozenExam = pending.exam ?: return FocusSessionRepository.SaveResult.JournalError
        if (frozenExam.id != exam.id) return FocusSessionRepository.SaveResult.JournalError
        return try {
            SqlExamRepository.getInstance(app).saveExam(frozenExam)
            applyPendingSave(pending)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            FocusSessionRepository.SaveResult.JournalError
        }
    }

    /** Replays the frozen exam upsert and journal operation after process death or a failed stage. */
    suspend fun resumePendingSave(): FocusSessionRepository.SaveResult {
        val pending = readPendingExamSave() ?: return if (hasPendingSave()) {
            FocusSessionRepository.SaveResult.JournalError
        } else {
            FocusSessionRepository.SaveResult.NoTime
        }
        return try {
            pending.exam?.let { SqlExamRepository.getInstance(app).saveExam(it) }
            applyPendingSave(pending)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            FocusSessionRepository.SaveResult.JournalError
        }
    }

    private fun applyPendingSave(pending: PendingExamSave): FocusSessionRepository.SaveResult {
        val result = timer.saveToToday(pending.questionCount, pending.operationId, pending.date)
        if (result is FocusSessionRepository.SaveResult.Saved) {
            val appliedDate = StudyRepository(app).sessionAppliedDate(pending.operationId)
                ?: pending.date
            val datedSegments = pending.segments.map { it.copy(date = appliedDate) }
            if (!studyLogs.addAll(datedSegments, pending.operationId)) {
                return FocusSessionRepository.SaveResult.JournalError
            }
            pending.wrongReasons.forEach { (id, reason) ->
                if (reason == "DIKKAT") {
                    val count = incrementAttentionErrorCount(id, pending.operationId)
                        ?: return FocusSessionRepository.SaveResult.JournalError
                    if (BranchOutcomeReviewPolicy.shouldAddToReview(reason, count) &&
                        !learning.markWrong(id, pending.operationId)) {
                        return FocusSessionRepository.SaveResult.JournalError
                    }
                } else if (BranchOutcomeReviewPolicy.shouldAddToReview(reason, 0) &&
                    !learning.markWrong(id, pending.operationId)) {
                    return FocusSessionRepository.SaveResult.JournalError
                }
            }
            val cleared = synchronized(OUTBOX_WRITE_LOCK) {
                val completedIds = readCompletedExamIdsStrict() ?: return@synchronized false
                pending.exam?.id?.let { completedIds.toMutableSet().apply { add(it) } }
                    ?.let { ids ->
                        val completedJson = JSONArray().apply { ids.sorted().forEach { put(it) } }.toString()
                        prefs.edit()
                            .putString(KEY_COMPLETED_EXAM_SAVE_IDS, completedJson)
                            .remove(KEY_PENDING_EXAM_SAVE)
                            .putString("splits", "[]")
                            .putString("wrong_outcomes", "{}")
                            .putString("wrong_outcome_reasons", "{}")
                            .putString("correct_outcomes", "{}")
                            .commit()
                    } ?: prefs.edit()
                        .remove(KEY_PENDING_EXAM_SAVE)
                        .putString("splits", "[]")
                        .putString("wrong_outcomes", "{}")
                        .putString("wrong_outcome_reasons", "{}")
                        .putString("correct_outcomes", "{}")
                        .commit()
            }
            if (!cleared) return FocusSessionRepository.SaveResult.JournalError
        }
        return result
    }


    fun wrongOutcomeScope(): String =
        prefs.getString("wrong_outcome_scope", "TYT|SAYISAL") ?: "TYT|SAYISAL"

    fun setWrongOutcomeScope(scope: String) {
        prefs.edit().putString("wrong_outcome_scope", scope).apply()
    }

    fun correctOutcomeIds(subject: String): Set<String> = readCorrectOutcomeIds()[subject].orEmpty()

    fun setCorrectOutcomeIds(subject: String, ids: Set<String>) {
        require(subject.isNotBlank())
        val all = readCorrectOutcomeIds().toMutableMap()
        if (ids.isEmpty()) all.remove(subject) else all[subject] = ids
        val json = JSONObject()
        all.forEach { (key, values) -> json.put(key, JSONArray(values.toList())) }
        prefs.edit().putString("correct_outcomes", json.toString()).apply()
    }

    /** Snapshot selected learning outcomes before a branch session is cleared on save. */
    fun previewBranchSummary(): BranchSummary {
        val activeScope = prefs.getString("wrong_outcome_scope", "").orEmpty()
        val activeSubjects = readSplits().map { it.label.substringBefore(" · ").trim() }
            .filter { it.isNotBlank() && it != "Genel Çalışma" }.toSet()
        val prefix = "$activeScope|"
        val wrongIds = readWrongOutcomeIds().filter { (key, _) ->
            key.startsWith(prefix) && key.substringAfterLast("|") in activeSubjects
        }.values.flatten().toSet()
        val correctIds = readCorrectOutcomeIds().filter { (key, _) ->
            key.startsWith(prefix) && key.substringAfterLast("|") in activeSubjects
        }.values.flatten().toSet()
        val byId = learning.outcomes().associateBy { it.id }
        return BranchSummary(
            correct = correctIds.mapNotNull(byId::get).sortedWith(compareBy<LearningOutcome> { it.subject }.thenBy { it.title }),
            wrong = wrongIds.mapNotNull(byId::get).sortedWith(compareBy<LearningOutcome> { it.subject }.thenBy { it.title })
        )
    }

    /** Strict reads for the durable outbox: malformed selections must never become an empty payload. */
    private fun readSplitsStrict(): List<Split> {
        val raw = prefs.getString("splits", null) ?: return emptyList()
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Split(
                label = item.getString("label").also { require(it.isNotBlank()) },
                elapsedMs = item.getLong("elapsedMs").also { require(it >= 0L) }
            )
        }
    }

    private fun readWrongOutcomeIdsStrict(): Map<String, Set<String>> {
        val json = JSONObject(prefs.getString("wrong_outcomes", "{}") ?: "{}")
        val result = linkedMapOf<String, Set<String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val array = json.getJSONArray(key)
            result[key] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        return result
    }

    private fun readCorrectOutcomeIdsStrict(): Map<String, Set<String>> {
        val json = JSONObject(prefs.getString("correct_outcomes", "{}") ?: "{}")
        val result = linkedMapOf<String, Set<String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val array = json.getJSONArray(key)
            result[key] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        return result
    }

    private fun readWrongOutcomeReasonsStrict(): Map<String, Map<String, String>> {
        val json = JSONObject(prefs.getString("wrong_outcome_reasons", "{}") ?: "{}")
        val result = linkedMapOf<String, Map<String, String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val nested = json.getJSONObject(key)
            val reasons = linkedMapOf<String, String>()
            val ids = nested.keys()
            while (ids.hasNext()) {
                val id = ids.next()
                val reason = nested.getString(id)
                require(reason == "BILGI" || reason == "DIKKAT")
                reasons[id] = reason
            }
            result[key] = reasons
        }
        return result
    }

    private fun readCorrectOutcomeIds(): Map<String, Set<String>> = try {
        val json = JSONObject(prefs.getString("correct_outcomes", "{}") ?: "{}")
        val result = mutableMapOf<String, Set<String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val array = json.optJSONArray(key) ?: JSONArray()
            result[key] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        result
    } catch (_: Exception) { emptyMap() }

    fun wrongOutcomeIds(subject: String): Set<String> = readWrongOutcomeIds()[subject].orEmpty()

    fun setWrongOutcomeIds(subject: String, ids: Set<String>) {
        require(subject.isNotBlank())
        val all = readWrongOutcomeIds().toMutableMap()
        if (ids.isEmpty()) all.remove(subject) else all[subject] = ids
        val json = JSONObject()
        all.forEach { (key, values) -> json.put(key, JSONArray(values.toList())) }
        prefs.edit().putString("wrong_outcomes", json.toString()).apply()
    }

    fun wrongOutcomeReasons(subject: String): Map<String, String> =
        readWrongOutcomeReasons()[subject].orEmpty()

    fun setWrongOutcomeReason(subject: String, outcomeId: String, reason: String) {
        require(subject.isNotBlank() && outcomeId.isNotBlank())
        require(reason in setOf("BILGI", "DIKKAT"))
        val all = readWrongOutcomeReasons().mapValues { it.value.toMutableMap() }.toMutableMap()
        val reasons = all.getOrPut(subject) { mutableMapOf() }
        reasons[outcomeId] = reason
        val json = JSONObject()
        all.forEach { (key, values) ->
            val nested = JSONObject()
            values.forEach { (id, value) -> nested.put(id, value) }
            json.put(key, nested)
        }
        prefs.edit().putString("wrong_outcome_reasons", json.toString()).apply()
    }

    private fun readWrongOutcomeReasons(): Map<String, Map<String, String>> = try {
        val json = JSONObject(prefs.getString("wrong_outcome_reasons", "{}") ?: "{}")
        val result = mutableMapOf<String, Map<String, String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val nested = json.optJSONObject(key) ?: JSONObject()
            val reasons = mutableMapOf<String, String>()
            val ids = nested.keys()
            while (ids.hasNext()) {
                val id = ids.next()
                val reason = nested.optString(id, "BILGI")
                if (reason in setOf("BILGI", "DIKKAT")) reasons[id] = reason
            }
            result[key] = reasons
        }
        result
    } catch (_: Exception) { emptyMap() }

    private fun incrementAttentionErrorCount(outcomeId: String, operationId: String): Int? =
        synchronized(OUTBOX_WRITE_LOCK) {
            incrementAttentionErrorCountLocked(outcomeId, operationId)
        }

    private fun incrementAttentionErrorCountLocked(outcomeId: String, operationId: String): Int? {
        val json = try {
            JSONObject(prefs.getString("attention_error_counts", "{}") ?: "{}")
        } catch (_: Exception) { return null }
        val applied = try {
            val array = JSONArray(prefs.getString("attention_applied_operations", "[]") ?: "[]")
            (0 until array.length()).map { array.getString(it) }.toMutableSet()
        } catch (_: Exception) { return null }
        val key = "$operationId:$outcomeId"
        if (key in applied) return json.optInt(outcomeId, 0)
        val count = (json.optInt(outcomeId, 0) + 1).coerceAtMost(10_000)
        json.put(outcomeId, count)
        applied.add(key)
        val appliedJson = JSONArray().apply { applied.forEach { put(it) } }
        val saved = prefs.edit()
            .putString("attention_error_counts", json.toString())
            .putString("attention_applied_operations", appliedJson.toString())
            .commit()
        return count.takeIf { saved }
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

    companion object {
        private val OUTBOX_WRITE_LOCK = Any()
        private const val KEY_PENDING_EXAM_SAVE = "pending_exam_save_v1"
        private const val KEY_COMPLETED_EXAM_SAVE_IDS = "completed_exam_save_ids_v1"
    }

    private fun readSplits(): List<Split> = try {
        val array = JSONArray(prefs.getString("splits", "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Split(item.optString("label", "Ders"), item.optLong("elapsedMs", 0L).coerceAtLeast(0L))
        }
    } catch (_: Exception) { emptyList() }
}
