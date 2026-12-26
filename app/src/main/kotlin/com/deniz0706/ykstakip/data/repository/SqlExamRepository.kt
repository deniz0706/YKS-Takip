package com.deniz0706.ykstakip.data.repository

import android.content.Context
import com.deniz0706.ykstakip.data.local.DatabaseHolder
import com.deniz0706.ykstakip.data.LegacyDataMigrator
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.domain.repository.ExamRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.squareup.sqldelight.Query
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.conflate
import org.json.JSONArray
import com.deniz0706.ykstakip.data.local.Exam_subjects
import com.deniz0706.ykstakip.data.local.Exams

class SqlExamRepository(private val context: Context) : ExamRepository {
    private val db = DatabaseHolder.get(context)

    private fun Exam_subjects.toSubject(): SubjectResult {
        val topics = JSONArray(weak_topics)
        return SubjectResult(
            subject, correct.toInt(), wrong.toInt(), blank.toInt(), time_minutes.toInt(),
            List(topics.length()) { topics.get(it) as String }
        )
    }

    private fun Exams.toExam(rows: List<Exam_subjects>) = Exam(
        id = id, title = title, date = date, type = ExamType.valueOf(type),
        aytField = ayt_field?.let { AytField.valueOf(it) },
        subjects = rows.map { it.toSubject() }, notes = notes.orEmpty(),
        publisher = publisher.orEmpty(), isBranchExam = is_branch_exam != 0L
    )

    // Only signal changes on the writer thread. Read parents and children in
    // one snapshot on IO, coalescing invalidations during large imports.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> observe(query: Query<*>, snapshot: () -> T): Flow<T> =
        callbackFlow<Unit> {
            val listener = object : Query.Listener {
                override fun queryResultsChanged() { trySend(Unit) }
            }
            query.addListener(listener)
            trySend(Unit)
            awaitClose { query.removeListener(listener) }
        }.conflate().map {
            db.transactionWithResult { snapshot() }
        }.flowOn(Dispatchers.IO)

    override fun getAllExams(): Flow<List<Exam>> {
        val queries = db.examQueriesQueries
        val query = queries.selectAllExams()
        return observe(query) {
            val subjects = queries.selectAllSubjects().executeAsList().groupBy { it.exam_id }
            query.executeAsList().map { it.toExam(subjects[it.id].orEmpty()) }
        }
    }

    override fun getExamById(id: Long): Flow<Exam?> {
        val queries = db.examQueriesQueries
        val query = queries.selectExamById(id)
        return observe(query) {
            query.executeAsOneOrNull()?.toExam(queries.selectSubjectsForExam(id).executeAsList())
        }
    }

    private fun insertSubjects(exam: Exam) {
        exam.subjects.forEach { subject ->
            db.examQueriesQueries.insertExamSubjects(
                exam.id, subject.subject, subject.correct.toLong(), subject.wrong.toLong(),
                subject.blank.toLong(), subject.timeMinutes.toLong(), JSONArray(subject.weakTopics).toString()
            )
        }
    }

    private fun insertNew(exam: Exam) {
        db.examQueriesQueries.insertExam(
            exam.id, exam.title, exam.date, exam.type.name,
            exam.aytField?.name, exam.notes, exam.publisher,
            if (exam.isBranchExam) 1L else 0L
        )
        insertSubjects(exam)
    }

    /** Same merge-only policy as full ZIP restore. A retry never replaces a local edit. */
    suspend fun importMissing(exams: List<Exam>): Int = withContext(Dispatchers.IO) {
        LegacyDataMigrator.ensureMigrationReadyForWrites(context)
        require(exams.distinctBy { it.id }.size == exams.size) { "Deneme kimlikleri benzersiz olmalı." }
        val queries = db.examQueriesQueries
        db.transactionWithResult {
            val existing = queries.selectAllExams().executeAsList().mapTo(hashSetOf()) { it.id }
            val additions = exams.filterNot { it.id in existing }
            additions.forEach(::insertNew)
            additions.size
        }
    }

    override suspend fun saveExam(exam: Exam) = withContext(Dispatchers.IO) {
        LegacyDataMigrator.ensureMigrationReadyForWrites(context)
        val queries = db.examQueriesQueries
        db.transaction {
            if (queries.selectExamById(exam.id).executeAsOneOrNull() == null) {
                insertNew(exam)
            } else {
                queries.updateExam(
                    exam.title, exam.date, exam.type.name,
                    exam.aytField?.name, exam.notes, exam.publisher,
                    if (exam.isBranchExam) 1L else 0L, exam.id
                )
                queries.deleteExamSubjects(exam.id)
                insertSubjects(exam)
            }
        }
    }

    override suspend fun deleteExam(id: Long) = withContext(Dispatchers.IO) {
        LegacyDataMigrator.ensureMigrationReadyForWrites(context)
        val queries = db.examQueriesQueries
        db.transaction {
            queries.deleteExamSubjects(id)
            queries.deleteExam(id)
        }
    }

    override suspend fun replaceAll(exams: List<Exam>) = withContext(Dispatchers.IO) {
        LegacyDataMigrator.ensureMigrationReadyForWrites(context)
        require(exams.map { it.id }.distinct().size == exams.size) { "Deneme kimlikleri benzersiz olmalı." }
        val queries = db.examQueriesQueries
        db.transaction {
            queries.deleteAllExamSubjects()
            queries.replaceAllExams()
            exams.forEach(::insertNew)
        }
    }

    override suspend fun nextId(): Long = withContext(Dispatchers.IO) {
        System.currentTimeMillis()
    }

    companion object {
        @Volatile private var instance: SqlExamRepository? = null
        fun getInstance(context: Context): SqlExamRepository =
            instance ?: synchronized(this) {
                instance ?: SqlExamRepository(context.applicationContext).also { instance = it }
            }
    }
}
