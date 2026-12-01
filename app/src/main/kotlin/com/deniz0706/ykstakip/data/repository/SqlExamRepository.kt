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

class SqlExamRepository(private val context: Context) : ExamRepository {
    private val db = DatabaseHolder.get(context)

    // SQLDelight query flows re-emit whenever the observed exams table changes.
    // A plain flow { emit(query.executeAsList()) } only publishes once and leaves
    // Home, Statistics and other consumers permanently stale after the first load.
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAllExams(): Flow<List<Exam>> {
        val query = db.examQueriesQueries.selectAllExams()
        return callbackFlow {
            val listener = object : Query.Listener {
                override fun queryResultsChanged() {
                    trySend(query.executeAsList())
                }
            }
            query.addListener(listener)
            trySend(query.executeAsList())
            awaitClose { query.removeListener(listener) }
        }.flowOn(Dispatchers.IO).map { rows ->
                withContext(Dispatchers.IO) {
                    rows.map { row ->
                        val subjects = db.examQueriesQueries
                            .selectSubjectsForExam(row.id)
                            .executeAsList()
                            .map {
                                SubjectResult(
                                    it.subject,
                                    it.correct.toInt(),
                                    it.wrong.toInt(),
                                    it.blank.toInt(),
                                    it.time_minutes.toInt()
                                )
                            }
                        Exam(
                            id = row.id,
                            title = row.title,
                            date = row.date,
                            type = ExamType.valueOf(row.type),
                            aytField = row.ayt_field?.let { AytField.valueOf(it) },
                            subjects = subjects,
                            notes = row.notes ?: "",
                            publisher = row.publisher ?: "",
                            isBranchExam = row.is_branch_exam != 0L
                        )
                    }
                }
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getExamById(id: Long): Flow<Exam?> {
        val query = db.examQueriesQueries.selectExamById(id)
        return callbackFlow {
            val listener = object : Query.Listener {
                override fun queryResultsChanged() {
                    trySend(query.executeAsOneOrNull())
                }
            }
            query.addListener(listener)
            trySend(query.executeAsOneOrNull())
            awaitClose { query.removeListener(listener) }
        }.flowOn(Dispatchers.IO).map { row ->
                withContext(Dispatchers.IO) {
                    row?.let {
                        val subjects = db.examQueriesQueries
                            .selectSubjectsForExam(it.id)
                            .executeAsList()
                            .map { subject ->
                                SubjectResult(
                                    subject.subject,
                                    subject.correct.toInt(),
                                    subject.wrong.toInt(),
                                    subject.blank.toInt(),
                                    subject.time_minutes.toInt()
                                )
                            }
                        Exam(
                            id = it.id,
                            title = it.title,
                            date = it.date,
                            type = ExamType.valueOf(it.type),
                            aytField = it.ayt_field?.let { field -> AytField.valueOf(field) },
                            subjects = subjects,
                            notes = it.notes ?: "",
                            publisher = it.publisher ?: "",
                            isBranchExam = it.is_branch_exam != 0L
                        )
                    }
                }
            }
    }

    override suspend fun saveExam(exam: Exam) = withContext(Dispatchers.IO) {
        LegacyDataMigrator.ensureMigrationReadyForWrites(context)
        val queries = db.examQueriesQueries
        db.transaction {
            if (queries.selectExamById(exam.id).executeAsOneOrNull() == null) {
                queries.insertExam(
                    exam.id, exam.title, exam.date, exam.type.name,
                    exam.aytField?.name, exam.notes, exam.publisher,
                    if (exam.isBranchExam) 1L else 0L
                )
            } else {
                queries.updateExam(
                    exam.title, exam.date, exam.type.name,
                    exam.aytField?.name, exam.notes, exam.publisher,
                    if (exam.isBranchExam) 1L else 0L, exam.id
                )
            }
            queries.deleteExamSubjects(exam.id)
            exam.subjects.forEach { subject ->
                queries.insertExamSubjects(exam.id, subject.subject, subject.correct.toLong(), subject.wrong.toLong(), subject.blank.toLong(), subject.timeMinutes.toLong())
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
            exams.forEach { exam ->
                queries.insertExam(
                    exam.id, exam.title, exam.date, exam.type.name,
                    exam.aytField?.name, exam.notes, exam.publisher,
                    if (exam.isBranchExam) 1L else 0L
                )
                exam.subjects.forEach { subject ->
                    queries.insertExamSubjects(exam.id, subject.subject, subject.correct.toLong(), subject.wrong.toLong(), subject.blank.toLong(), subject.timeMinutes.toLong())
                }
            }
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
