package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.data.local.DatabaseHolder
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import com.deniz0706.ykstakip.domain.model.QuestionStatus
import com.deniz0706.ykstakip.domain.model.StudyDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * One-time migration from SharedPreferences to SQLDelight.
 * Every insert is safe to repeat so an interrupted migration can resume.
 */
object LegacyDataMigrator {
    private const val PREFS = "yks_takip_prefs"
    private const val KEY_MIGRATED_TO_SQL = "migrated_to_sqldelight_persistent_v2"

    fun isMigrationComplete(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MIGRATED_TO_SQL, false)

    suspend fun migrateIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIGRATED_TO_SQL, false)) return@withContext

        migrateExams(app, prefs)
        // Study history, learning/photos and weekly plans intentionally
        // remain on their existing repositories until their UI, backup,
        // timer and archive paths can move together without split storage.

        // Set only after every migration step has completed successfully.
        check(prefs.edit().putBoolean(KEY_MIGRATED_TO_SQL, true).commit()) {
            "Veri aktarımı tamamlandı işareti kaydedilemedi; güvenli tekrar deneme yapılacak."
        }
    }

    /**
     * Parse every legacy row before writing any row from that collection.
     * A malformed record must never be silently skipped and then marked migrated.
     * Inserts remain idempotent, so a later retry can safely resume other collections.
     */
    private fun <T> parseLegacyArray(
        raw: String,
        label: String,
        parse: (JSONObject) -> T
    ): List<T> {
        val array = try {
            JSONArray(raw)
        } catch (error: Exception) {
            throw IllegalStateException("$label verisi okunamadı; özgün kayıtlar korunuyor.", error)
        }
        return (0 until array.length()).map { index ->
            val item = try {
                array.getJSONObject(index)
            } catch (error: Exception) {
                throw IllegalStateException("$label içindeki ${index + 1}. kayıt okunamadı.", error)
            }
            try {
                parse(item)
            } catch (error: Exception) {
                throw IllegalStateException("$label içindeki ${index + 1}. kayıt geçersiz.", error)
            }
        }
    }

    fun ensureMigrationReadyForWrites(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIGRATED_TO_SQL, false)) return
        val exams = prefs.getString("exams_json", null)
        val hasLegacyPayload = listOf(exams).any {
            !it.isNullOrBlank() && it.trim() != "[]" && it.trim() != "null"
        }
        check(!hasLegacyPayload) {
            "Eski kayıtların aktarımı tamamlanmadı. Veri güvenliği için yeni kayıt işlemi durduruldu."
        }
    }

    private fun migrateExams(app: Context, prefs: android.content.SharedPreferences) {
        val raw = prefs.getString("exams_json", null)?.takeIf { it.isNotBlank() } ?: return
        val exams = parseLegacyArray(raw, "Deneme kayıtları") { Exam.fromJson(it) }
        check(exams.distinctBy { it.id }.size == exams.size) { "Eski deneme kimlikleri çakışıyor. Özgün kayıtlar korunuyor." }
        if (exams.isEmpty()) return
        val database = DatabaseHolder.get(app)
        val queries = database.examQueriesQueries
        exams.forEach { exam ->
            // Parent and all subject rows commit together. A retry can repair
            // an incomplete earlier migration without replacing user edits.
            database.transaction {
                queries.insertExamBulk(
                    exam.id, exam.title, exam.date, exam.type.name,
                    exam.aytField?.name, exam.notes, exam.publisher,
                    if (exam.isBranchExam) 1L else 0L
                )
                val existing = queries.selectSubjectsForExam(exam.id).executeAsList()
                if (existing.size >= exam.subjects.size) return@transaction
                val parent = queries.selectExamById(exam.id).executeAsOne()
                if (parent.title != exam.title || parent.date != exam.date || parent.type != exam.type.name ||
                    parent.ayt_field != exam.aytField?.name || parent.notes.orEmpty() != exam.notes ||
                    parent.publisher.orEmpty() != exam.publisher || (parent.is_branch_exam != 0L) != exam.isBranchExam
                ) return@transaction
                // An interrupted legacy insert can leave an exact prefix. Never
                // delete edited SQL rows to make their count match stale JSON.
                for ((index, row) in existing.withIndex()) {
                    val old = exam.subjects[index]
                    if (row.subject != old.subject || row.correct != old.correct.toLong() ||
                        row.wrong != old.wrong.toLong() || row.blank != old.blank.toLong() ||
                        row.time_minutes != old.timeMinutes.toLong() ||
                        row.weak_topics != JSONArray(old.weakTopics).toString()
                    ) return@transaction
                }
                exam.subjects.drop(existing.size).forEach { subject ->
                    queries.insertExamSubjects(
                        exam.id, subject.subject, subject.correct.toLong(),
                        subject.wrong.toLong(), subject.blank.toLong(), subject.timeMinutes.toLong(),
                        JSONArray(subject.weakTopics).toString()
                    )
                }
            }
        }
    }

    private fun parseLearningOutcome(json: JSONObject): LearningOutcome =
        LearningOutcome(
            id = json.getString("id"),
            examType = json.optString("examType", "TYT"),
            subject = json.optString("subject", ""),
            topic = json.optString("topic", ""),
            title = json.optString("title", ""),
            completed = json.optBoolean("completed"),
            reviewRequested = json.optBoolean("reviewRequested"),
            wrongCount = json.optInt("wrongCount"),
            acknowledgedWrongCount = json.optInt("acknowledgedWrongCount"),
            nextReviewDate = json.optString("nextReviewDate", ""),
            reviewLevel = json.optInt("reviewLevel"),
            lastReviewedDate = json.optString("lastReviewedDate", ""),
            custom = json.optBoolean("custom"),
            completedSubtopics = (json.optJSONArray("completedSubtopics") ?: JSONArray()).let { a ->
                (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }.distinct()
            },
            completedDate = json.optString("completedDate", "")
        )

    private fun parseQuestionCard(json: JSONObject): QuestionCard {
        val p = json.optJSONArray("photos") ?: JSONArray()
        return QuestionCard(
            id = json.getString("id"),
            outcomeId = json.optString("outcomeId", ""),
            title = json.optString("title", ""),
            notes = json.optString("notes", ""),
            status = runCatching { QuestionStatus.valueOf(json.optString("status")) }.getOrDefault(QuestionStatus.GERI_DON),
            createdAt = json.optString("createdAt", ""),
            dueDate = json.optString("dueDate", ""),
            reviewCount = json.optInt("reviewCount"),
            photos = (0 until p.length()).map { p.getString(it) }
        )
    }

    private fun migrateStudyDays(app: Context) {
        val prefs = app.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
        val raw = prefs.getString("study_days", null)?.takeIf { it.isNotBlank() } ?: return
        val days = parseLegacyArray(raw, "Çalışma geçmişi") { obj ->
            StudyDay(
                date = obj.getString("date"),
                questionCount = obj.getInt("questionCount"),
                studyMinutes = obj.getInt("studyMinutes"),
                estimated = obj.optBoolean("estimated", false)
            )
        }
        if (days.isEmpty()) return
        val db = DatabaseHolder.get(app)
        days.forEach { day ->
            db.studyDayQueriesQueries.insertStudyDayBulk(
                date = day.date,
                question_count = day.questionCount.toLong(),
                study_minutes = day.studyMinutes.toLong(),
                estimated = if (day.estimated) 1 else 0
            )
        }
    }

    private fun migrateStudyPlan(app: Context) {
        val prefs = app.getSharedPreferences("yks_takip_study_plan", Context.MODE_PRIVATE)
        val raw = prefs.getString("study_plan_items", null) ?: return
        val items = parseLegacyArray(raw, "Haftalık çalışma planı") { obj ->
            StudyPlanItem(
                id = obj.getLong("id"),
                dayOfWeek = obj.getInt("dayOfWeek"),
                startTime = obj.getString("startTime"),
                endTime = obj.getString("endTime"),
                subject = obj.getString("subject"),
                topic = obj.optString("topic", ""),
                completed = obj.optBoolean("completed", false),
                completedWeek = obj.optString("completedWeek", "")
            )
        }
        if (items.isEmpty()) return
        val db = DatabaseHolder.get(app)
        items.forEach { item ->
            db.studyPlanQueriesQueries.insertStudyPlanItemBulk(
                item.id,
                item.dayOfWeek.toLong(),
                item.startTime,
                item.endTime,
                item.subject,
                item.topic,
                if (item.completed) 1L else 0L,
                item.completedWeek
            )
        }
    }

    private fun migrateLearning(app: Context) {
        val prefs = app.getSharedPreferences("yks_learning_journal", Context.MODE_PRIVATE)
        val outcomesRaw = prefs.getString("outcomes", "[]") ?: "[]"
        val questionsRaw = prefs.getString("questions", "[]") ?: "[]"

        val outcomes = parseLegacyArray(outcomesRaw, "Öğrenme kayıtları", ::parseLearningOutcome)
        val questions = parseLegacyArray(questionsRaw, "Soru kartları", ::parseQuestionCard)

        if (outcomes.isEmpty() && questions.isEmpty()) return

        val db = DatabaseHolder.get(app)
        val queries = db.learningQueriesQueries
        outcomes.forEach { outcome ->
            queries.insertLearningOutcomeBulk(
                outcome.id, outcome.examType, outcome.subject, outcome.topic, outcome.title,
                if (outcome.completed) 1L else 0L,
                if (outcome.reviewRequested) 1L else 0L,
                outcome.wrongCount.toLong(), outcome.acknowledgedWrongCount.toLong(),
                outcome.nextReviewDate, outcome.reviewLevel.toLong(), outcome.lastReviewedDate,
                if (outcome.custom) 1L else 0L, outcome.completedDate,
                JSONArray(outcome.completedSubtopics.distinct()).toString()
            )
        }
        questions.forEach { question ->
            queries.insertQuestionCardBulk(
                question.id, question.outcomeId, question.title, question.notes,
                question.status.name, question.createdAt, question.dueDate,
                question.reviewCount.toLong(), JSONArray(question.photos.distinct()).toString()
            )
        }
    }

    private data class StudyPlanItem(
        val id: Long, val dayOfWeek: Int, val startTime: String, val endTime: String,
        val subject: String, val topic: String, val completed: Boolean, val completedWeek: String
    )
}
