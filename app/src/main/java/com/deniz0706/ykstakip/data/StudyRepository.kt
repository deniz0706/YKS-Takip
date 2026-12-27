package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.FocusSessionSaveMath
import android.content.Context
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.widget.StudySummaryWidgetProvider
import org.json.JSONArray
import org.json.JSONObject

class StudyRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("Çalışma geçmişi")

    fun getAll(): List<StudyDay> {
        val raw = prefs.getString(KEY_STUDY_DAYS, null) ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map {
                val obj = array.getJSONObject(it)
                StudyDay(
                    date = obj.getString("date"),
                    questionCount = obj.getInt("questionCount"),
                    studyMinutes = obj.getInt("studyMinutes"),
                    estimated = obj.optBoolean("estimated", false)
                )
            }.sortedBy { it.date }
        } catch (_: Exception) {
            writeGuard.markUnreadable()
            emptyList()
        }
    }

    fun get(date: String): StudyDay? = getAll().find { it.date == date }

    fun save(studyDay: StudyDay) = synchronized(SESSION_WRITE_LOCK) {
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.date == studyDay.date }
        if (index >= 0) current[index] = studyDay else current.add(studyDay)
        persist(current)
    }

    /** Keep the read and write under the same lock as widget and session updates. */
    internal fun addMinutes(date: String, minutes: Int): Boolean = synchronized(SESSION_WRITE_LOCK) {
        val day = get(date)
        writeGuard.requireWritable()
        val updated = StudyTimeAddition.add(day, date, minutes) ?: return false
        save(updated)
        true
    }

    fun addQuestions(date: String, count: Int) = synchronized(SESSION_WRITE_LOCK) {
        require(count > 0)
        val day = get(date) ?: StudyDay(date, 0, 0)
        writeGuard.requireWritable()
        save(day.copy(questionCount = Math.addExact(day.questionCount, count)))
    }

    fun delete(date: String) = synchronized(SESSION_WRITE_LOCK) {
        persist(getAll().filterNot { it.date == date })
    }

    fun hasUnreadableLegacyData(): Boolean = writeGuard.isBlocked

    /**
     * Applies one focus/exam save exactly once. Question and time stages are
     * committed with the daily row, so a retry after process death cannot add
     * questions twice. A daily-limit result keeps the time stage pending while
     * preserving the already-applied question stage.
     */
    private data class SessionOperationStage(
        val questionsApplied: Boolean,
        val minutesApplied: Boolean,
        val minutesDate: String?
    )

    private fun readSessionOperationStages(): MutableMap<String, SessionOperationStage>? = try {
        val raw = prefs.getString(KEY_SESSION_OPERATIONS, "[]") ?: "[]"
        val array = JSONArray(raw)
        val parsed = mutableMapOf<String, SessionOperationStage>()
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val id = (item.get("id") as String).also { require(it.isNotBlank() && it !in parsed) }
            val minutesDate = if (item.has("minutesDate") && !item.isNull("minutesDate")) {
                (item.get("minutesDate") as String).also { require(it.isNotBlank()) }
            } else null
            val questionsApplied = item.get("questionsApplied") as Boolean
            val minutesApplied = item.get("minutesApplied") as Boolean
            require(minutesApplied == !minutesDate.isNullOrBlank()) {
                "minutesApplied and minutesDate must describe the same committed stage."
            }
            parsed[id] = SessionOperationStage(
                questionsApplied = questionsApplied,
                minutesApplied = minutesApplied,
                minutesDate = minutesDate
            )
        }
        parsed
    } catch (_: Exception) {
        writeGuard.markUnreadable()
        null
    }

    /** Date on which this operation's minutes were actually committed. */
    fun sessionAppliedDate(operationId: String): String? {
        val stages = readSessionOperationStages() ?: return null
        return stages[operationId]?.takeIf { it.minutesApplied }?.minutesDate
    }

    fun applySession(
        date: String,
        questionCount: Int,
        studyMinutes: Int,
        operationId: String
    ): SessionApplyResult = synchronized(SESSION_WRITE_LOCK) {
        applySessionLocked(date, questionCount, studyMinutes, operationId)
    }

    private fun applySessionLocked(
        date: String,
        questionCount: Int,
        studyMinutes: Int,
        operationId: String
    ): SessionApplyResult {
        require(date.isNotBlank() && operationId.isNotBlank())
        require(questionCount >= 0 && studyMinutes >= 0)
        val current = getAll().toMutableList()
        if (writeGuard.isBlocked) return SessionApplyResult.JournalError
        val operationStages = readSessionOperationStages()
            ?: return SessionApplyResult.JournalError
        val stage = operationStages[operationId] ?: SessionOperationStage(false, false, null)
        if (stage.minutesApplied) return SessionApplyResult.AlreadyApplied

        val index = current.indexOfFirst { it.date == date }
        val previous = if (index >= 0) current[index] else StudyDay(date, 0, 0)
        val questionsToAdd = if (stage.questionsApplied) 0 else questionCount
        if (previous.questionCount > Int.MAX_VALUE - questionsToAdd) return SessionApplyResult.JournalError
        val fits = FocusSessionSaveMath.fitsDailyLimit(previous.studyMinutes, studyMinutes)
        val minutesToAdd = if (fits && !stage.minutesApplied) studyMinutes else 0
        if (index >= 0) {
            current[index] = previous.copy(
                questionCount = previous.questionCount + questionsToAdd,
                studyMinutes = previous.studyMinutes + minutesToAdd
            )
        } else {
            current.add(previous.copy(
                questionCount = questionsToAdd,
                studyMinutes = minutesToAdd
            ))
        }

        val nextStages = operationStages.toMutableMap()
        nextStages[operationId] = SessionOperationStage(
            questionsApplied = stage.questionsApplied || questionCount > 0,
            minutesApplied = stage.minutesApplied || fits,
            minutesDate = if (fits) date else stage.minutesDate
        )
        val operationsJson = JSONArray().apply {
            nextStages.forEach { (id, flags) ->
                put(JSONObject().put("id", id)
                    .put("questionsApplied", flags.questionsApplied)
                    .put("minutesApplied", flags.minutesApplied)
                    .put("minutesDate", flags.minutesDate))
            }
        }.toString()
        val daysJson = JSONArray().apply {
            current.sortedBy { it.date }.forEach { day ->
                put(JSONObject().apply {
                    put("date", day.date)
                    put("questionCount", day.questionCount)
                    put("studyMinutes", day.studyMinutes)
                    put("estimated", day.estimated)
                })
            }
        }.toString()
        writeGuard.requireWritable()
        val saved = prefs.edit()
            .putString(KEY_STUDY_DAYS, daysJson)
            .putString(KEY_SESSION_OPERATIONS, operationsJson)
            .remove(KEY_BEFORE_IMPORT)
            .remove(KEY_AFTER_IMPORT)
            .commit()
        if (!saved) return SessionApplyResult.JournalError
        updateWidgetBestEffort()
        return if (fits) SessionApplyResult.Saved else SessionApplyResult.DailyLimit
    }

    enum class SessionApplyResult { Saved, AlreadyApplied, DailyLimit, JournalError }

    /** Widget refresh is best-effort and must never change a committed journal result. */
    private fun updateWidgetBestEffort() {
        runCatching { StudySummaryWidgetProvider.updateAll(app) }
    }

    private fun persist(days: List<StudyDay>) {
        writeGuard.requireWritable()
        val array = JSONArray()
        days.sortedBy { it.date }.forEach { day ->
            array.put(JSONObject().apply {
                put("date", day.date)
                put("questionCount", day.questionCount)
                put("studyMinutes", day.studyMinutes)
                put("estimated", day.estimated)
            })
        }
        check(prefs.edit()
            .putString(KEY_STUDY_DAYS, array.toString())
            .remove(KEY_BEFORE_IMPORT)
            .remove(KEY_AFTER_IMPORT)
            .commit()) { "Çalışma geçmişi kaydedilemedi." }
        updateWidgetBestEffort()
    }

    /** Atomic merge. Existing days stay unchanged unless user explicitly allows overwrites. */
    fun importDays(incoming: List<StudyDay>, overwrite: Boolean = false): Int = synchronized(SESSION_WRITE_LOCK) {
        val current = getAll()
        writeGuard.requireWritable()
        val merged = current.associateBy { it.date }.toMutableMap()
        var changes = 0
        for (day in incoming) {
            if (merged[day.date] == null || (overwrite && merged[day.date] != day)) {
                merged[day.date] = day
                changes++
            }
        }
        if (changes == 0) return 0
        val raw = prefs.getString(KEY_STUDY_DAYS, "[]") ?: "[]"
        val json = JSONArray()
        merged.values.sortedBy { it.date }.forEach { day ->
            json.put(JSONObject().apply {
                put("date", day.date)
                put("questionCount", day.questionCount)
                put("studyMinutes", day.studyMinutes)
                put("estimated", day.estimated)
            })
        }
        val updated = json.toString()
        require(prefs.edit().putString(KEY_BEFORE_IMPORT, raw)
            .putString(KEY_AFTER_IMPORT, updated)
            .putString(KEY_STUDY_DAYS, updated).commit()) {
            "Çalışma geçmişi kaydedilemedi."
        }
        updateWidgetBestEffort()
        return changes
    }

    fun canUndoLastImport(): Boolean {
        getAll()
        if (writeGuard.isBlocked) return false
        return StudyBackupManager.canUndoImport(
            prefs.getString(KEY_BEFORE_IMPORT, null),
            prefs.getString(KEY_AFTER_IMPORT, null),
            prefs.getString(KEY_STUDY_DAYS, null)
        )
    }

    fun undoLastImport(): Boolean = synchronized(SESSION_WRITE_LOCK) {
        if (!canUndoLastImport()) return false
        val previous = prefs.getString(KEY_BEFORE_IMPORT, null) ?: return false
        val restored = prefs.edit().putString(KEY_STUDY_DAYS, previous)
            .remove(KEY_BEFORE_IMPORT)
            .remove(KEY_AFTER_IMPORT).commit()
        if (restored) updateWidgetBestEffort()
        return restored
    }

    companion object {
        private val SESSION_WRITE_LOCK = Any()
        private const val KEY_STUDY_DAYS = "study_days"
        private const val KEY_BEFORE_IMPORT = "study_before_import"
        private const val KEY_AFTER_IMPORT = "study_after_import"
        private const val KEY_SESSION_OPERATIONS = "applied_session_operations"
    }
}
