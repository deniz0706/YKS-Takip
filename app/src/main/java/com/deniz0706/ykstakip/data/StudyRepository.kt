package com.deniz0706.ykstakip.data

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

    fun save(studyDay: StudyDay) {
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.date == studyDay.date }
        if (index >= 0) current[index] = studyDay else current.add(studyDay)
        persist(current)
    }

    fun delete(date: String) {
        persist(getAll().filterNot { it.date == date })
    }

    fun hasUnreadableLegacyData(): Boolean = writeGuard.isBlocked

    /**
     * Applies one focus/exam save exactly once. Question and time stages are
     * committed with the daily row, so a retry after process death cannot add
     * questions twice. A daily-limit result keeps the time stage pending while
     * preserving the already-applied question stage.
     */
    fun applySession(
        date: String,
        questionCount: Int,
        studyMinutes: Int,
        operationId: String
    ): SessionApplyResult {
        require(date.isNotBlank() && operationId.isNotBlank())
        require(questionCount >= 0 && studyMinutes >= 0)
        val current = getAll().toMutableList()
        if (writeGuard.isBlocked) return SessionApplyResult.JournalError
        val operationStages = try {
            val raw = prefs.getString(KEY_SESSION_OPERATIONS, "[]") ?: "[]"
            val array = JSONArray(raw)
            val parsed = mutableMapOf<String, Pair<Boolean, Boolean>>()
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                parsed[item.getString("id")] =
                    item.optBoolean("questionsApplied") to item.optBoolean("minutesApplied")
            }
            parsed
        } catch (_: Exception) {
            writeGuard.markUnreadable()
            return SessionApplyResult.JournalError
        }
        val stage = operationStages[operationId] ?: (false to false)
        if (stage.second) return SessionApplyResult.AlreadyApplied

        val index = current.indexOfFirst { it.date == date }
        val previous = if (index >= 0) current[index] else StudyDay(date, 0, 0)
        val questionsToAdd = if (stage.first) 0 else questionCount
        val fits = FocusSessionSaveMath.fitsDailyLimit(previous.studyMinutes, studyMinutes)
        val minutesToAdd = if (fits && !stage.second) studyMinutes else 0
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
        nextStages[operationId] = (stage.first || questionCount > 0) to (stage.second || fits)
        val operationsJson = JSONArray().apply {
            nextStages.forEach { (id, flags) ->
                put(JSONObject().put("id", id)
                    .put("questionsApplied", flags.first)
                    .put("minutesApplied", flags.second))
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
        StudySummaryWidgetProvider.updateAll(app)
        return if (fits) SessionApplyResult.Saved else SessionApplyResult.DailyLimit
    }

    enum class SessionApplyResult { Saved, AlreadyApplied, DailyLimit, JournalError }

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
        prefs.edit()
            .putString(KEY_STUDY_DAYS, array.toString())
            .remove(KEY_BEFORE_IMPORT)
            .remove(KEY_AFTER_IMPORT)
            .apply()
        StudySummaryWidgetProvider.updateAll(app)
    }

    /** Atomic merge. Existing days stay unchanged unless user explicitly allows overwrites. */
    fun importDays(incoming: List<StudyDay>, overwrite: Boolean = false): Int {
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
        StudySummaryWidgetProvider.updateAll(app)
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

    fun undoLastImport(): Boolean {
        if (!canUndoLastImport()) return false
        val previous = prefs.getString(KEY_BEFORE_IMPORT, null) ?: return false
        val restored = prefs.edit().putString(KEY_STUDY_DAYS, previous)
            .remove(KEY_BEFORE_IMPORT)
            .remove(KEY_AFTER_IMPORT).commit()
        if (restored) StudySummaryWidgetProvider.updateAll(app)
        return restored
    }

    companion object {
        private const val KEY_STUDY_DAYS = "study_days"
        private const val KEY_BEFORE_IMPORT = "study_before_import"
        private const val KEY_AFTER_IMPORT = "study_after_import"
        private const val KEY_SESSION_OPERATIONS = "applied_session_operations"
    }
}
