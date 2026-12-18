package com.deniz0706.ykstakip.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.data.repository.SqlExamRepository
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
class ExamSessionSaveOutboxTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        listOf(
            "yks_exam_session_v1",
            "yks_focus_session",
            "yks_takip_study",
            "yks_subject_study_logs",
            "yks_learning_journal"
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun zeroQuestionTimedExamCanReplaySubjectLogsAfterDailyStageAlreadyCommitted() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logPrefs = context.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)
        logPrefs.edit().putString("entries", "{corrupt").commit()

        val timer = FocusSessionRepository(context)
        val exam = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        exam.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val first = exam.saveToToday(questionCount = 0)
        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, first::class.java)
        assertEquals(1, StudyRepository(context).get(today)!!.studyMinutes)
        assertEquals(0, StudyRepository(context).get(today)!!.questionCount)

        logPrefs.edit().putString("entries", "[]").commit()
        val retry = ExamSessionRepository(context).saveToToday(questionCount = 0)

        assertTrue(retry is FocusSessionRepository.SaveResult.Saved)
        assertEquals(1, StudyRepository(context).get(today)!!.studyMinutes)
        assertEquals(1, StudySessionLogRepository(context).recent().size)
        assertTrue(!context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .contains("pending_exam_save_v1"))
    }

    @Test
    fun unresolvedFocusDailySaveBlocksCreationOfExamOutbox() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE).edit()
            .putString("save_operation_id", "focus-save-pending")
            .putString("save_operation_date", today)
            .commit()

        val result = ExamSessionRepository(context).saveToToday(questionCount = 12)

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertTrue(!context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .contains("pending_exam_save_v1"))
        assertTrue(FocusSessionRepository(context).hasPendingDailySaveOperation())
    }

    @Test
    fun retryAfterSubjectLogFailureReplaysSameOperationWithoutDuplicatingDailyJournal() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logPrefs = context.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)
        logPrefs.edit().putString("entries", "{corrupt").commit()

        val timer = FocusSessionRepository(context)
        val exam = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        exam.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val first = exam.saveToToday(questionCount = 10)
        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, first::class.java)
        assertTrue(context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .contains("pending_exam_save_v1"))

        val daily = StudyRepository(context).get(today)!!
        assertEquals(10, daily.questionCount)
        assertEquals(1, daily.studyMinutes)

        // Simulate repairing the separate subject-log JSON store, then retry
        // after a fresh repository instance is created.
        logPrefs.edit().putString("entries", "[]").commit()
        val retry = ExamSessionRepository(context).saveToToday(questionCount = 999)

        assertTrue(retry is FocusSessionRepository.SaveResult.Saved)
        val after = StudyRepository(context).get(today)!!
        assertEquals(10, after.questionCount)
        assertEquals(1, after.studyMinutes)
        assertEquals(1, StudySessionLogRepository(context).recent().size)
        assertTrue(!context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .contains("pending_exam_save_v1"))
    }
    @Test
    fun examSnapshotIsDurableBeforeSqlAndCanBeReplayedAfterSubjectLogFailure() = runBlocking {
        val logPrefs = context.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)
        logPrefs.edit().putString("entries", "{corrupt").commit()

        val timer = FocusSessionRepository(context)
        val examSession = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        examSession.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 120_000L, running = false)

        val exam = Exam(
            id = System.currentTimeMillis() + 10_000L,
            title = "Outbox replay test",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            type = ExamType.TYT,
            subjects = listOf(SubjectResult("Matematik", 30, 5, 5, 40))
        )

        val first = examSession.saveExamAndJournal(exam)
        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, first::class.java)

        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val pending = JSONObject(sessionPrefs.getString("pending_exam_save_v1", null)!!)
        assertEquals(exam.id, pending.getJSONObject("exam").getLong("id"))

        val sqlRepo = SqlExamRepository.getInstance(context)
        val savedBeforeRetry = sqlRepo.getAllExams().first().single { it.id == exam.id }
        assertEquals(exam.title, savedBeforeRetry.title)

        // A fresh repository instance represents process recreation. The exact
        // frozen SQL row is upserted again before the pending journal is replayed.
        logPrefs.edit().putString("entries", "[]").commit()
        val retry = ExamSessionRepository(context).resumePendingSave()

        assertTrue(retry is FocusSessionRepository.SaveResult.Saved)
        assertEquals(1, sqlRepo.getAllExams().first().count { it.id == exam.id })
        assertTrue(!sessionPrefs.contains("pending_exam_save_v1"))
        sqlRepo.deleteExam(exam.id)
    }

    @Test
    fun invalidPendingDateIsReportedAsJournalErrorAndPreserved() = runBlocking {
        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = JSONObject()
            .put("operationId", "stable-op")
            .put("date", "2026-99-45")
            .put("questionCount", 0)
            .put("segments", org.json.JSONArray())
            .put("wrongReasons", JSONObject())
            .toString()
        sessionPrefs.edit().putString("pending_exam_save_v1", corrupt).commit()

        val result = ExamSessionRepository(context).resumePendingSave()

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertTrue(ExamSessionRepository(context).hasPendingSave())
        assertEquals(corrupt, sessionPrefs.getString("pending_exam_save_v1", null))
    }

    @Test
    fun blankPendingSubjectIsReportedAsJournalErrorAndPreserved() = runBlocking {
        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val segment = JSONObject()
            .put("date", "2026-12-18")
            .put("subject", " ")
            .put("topic", "Limit")
            .put("durationMs", 60_000L)
        val corrupt = JSONObject()
            .put("operationId", "stable-op")
            .put("date", "2026-12-18")
            .put("questionCount", 0)
            .put("segments", org.json.JSONArray().put(segment))
            .put("wrongReasons", JSONObject())
            .toString()
        sessionPrefs.edit().putString("pending_exam_save_v1", corrupt).commit()

        val result = ExamSessionRepository(context).resumePendingSave()

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertTrue(ExamSessionRepository(context).hasPendingSave())
        assertEquals(corrupt, sessionPrefs.getString("pending_exam_save_v1", null))
    }

    @Test
    fun blankPendingOperationIdIsReportedAsJournalErrorAndPreserved() = runBlocking {
        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = JSONObject()
            .put("operationId", " ")
            .put("date", "2026-12-18")
            .put("questionCount", 0)
            .put("segments", org.json.JSONArray())
            .put("wrongReasons", JSONObject())
            .toString()
        sessionPrefs.edit().putString("pending_exam_save_v1", corrupt).commit()

        val result = ExamSessionRepository(context).resumePendingSave()

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertTrue(ExamSessionRepository(context).hasPendingSave())
        assertEquals(corrupt, sessionPrefs.getString("pending_exam_save_v1", null))
    }

    @Test
    fun malformedPendingOutboxIsReportedAsJournalErrorAndPreserved() = runBlocking {
        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = "{broken-pending-outbox"
        sessionPrefs.edit().putString("pending_exam_save_v1", corrupt).commit()

        val result = ExamSessionRepository(context).resumePendingSave()

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertTrue(ExamSessionRepository(context).hasPendingSave())
        assertEquals(corrupt, sessionPrefs.getString("pending_exam_save_v1", null))
    }

    @Test
    fun malformedSplitHistoryBlocksOutboxCreationWithoutOverwritingIt() {
        val timer = FocusSessionRepository(context)
        val exam = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        exam.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = "{broken-splits"
        sessionPrefs.edit().putString("splits", corrupt).commit()

        val result = exam.saveToToday(8)

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertEquals(corrupt, sessionPrefs.getString("splits", null))
        assertTrue(!sessionPrefs.contains("pending_exam_save_v1"))
        assertEquals(60_000L, timer.snapshot().elapsedMs)
    }

    @Test
    fun malformedWrongOutcomeSelectionBlocksOutboxCreationWithoutOverwritingIt() {
        val timer = FocusSessionRepository(context)
        val exam = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        exam.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = "{broken-wrong-outcomes"
        sessionPrefs.edit().putString("wrong_outcomes", corrupt).commit()

        val result = exam.saveToToday(8)

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertEquals(corrupt, sessionPrefs.getString("wrong_outcomes", null))
        assertTrue(!sessionPrefs.contains("pending_exam_save_v1"))
        assertEquals(60_000L, timer.snapshot().elapsedMs)
    }

    @Test
    fun malformedCorrectOutcomeSelectionBlocksOutboxCreationWithoutOverwritingIt() {
        val timer = FocusSessionRepository(context)
        val exam = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        exam.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = "{broken-correct-outcomes"
        sessionPrefs.edit().putString("correct_outcomes", corrupt).commit()

        val result = exam.saveToToday(8)

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertEquals(corrupt, sessionPrefs.getString("correct_outcomes", null))
        assertTrue(!sessionPrefs.contains("pending_exam_save_v1"))
        assertEquals(60_000L, timer.snapshot().elapsedMs)
    }

    @Test
    fun concurrentFullExamRetriesShareOneOutboxAndOneSetOfRecords() = runBlocking {
        val timer = FocusSessionRepository(context)
        val examSession = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        examSession.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 120_000L, running = false)

        val exam = Exam(
            id = System.currentTimeMillis() + 20_000L,
            title = "Concurrent outbox test",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            type = ExamType.TYT,
            subjects = listOf(SubjectResult("Matematik", 30, 5, 5, 40))
        )

        val results = coroutineScope {
            val first = async(Dispatchers.IO) {
                ExamSessionRepository(context).saveExamAndJournal(exam)
            }
            val second = async(Dispatchers.IO) {
                ExamSessionRepository(context).saveExamAndJournal(exam)
            }
            listOf(first.await(), second.await())
        }

        assertTrue(results.all { it is FocusSessionRepository.SaveResult.Saved })
        val today = exam.date
        assertEquals(40, StudyRepository(context).get(today)!!.questionCount)
        assertEquals(2, StudyRepository(context).get(today)!!.studyMinutes)
        assertEquals(1, StudySessionLogRepository(context).recent().size)

        // A retry arriving after the first request fully completed must be
        // recognized by the completed-exam ledger, not create a new operation.
        val repeated = ExamSessionRepository(context).saveExamAndJournal(exam)
        assertTrue(repeated is FocusSessionRepository.SaveResult.Saved)
        assertEquals(40, StudyRepository(context).get(today)!!.questionCount)
        assertEquals(2, StudyRepository(context).get(today)!!.studyMinutes)
        assertEquals(1, StudySessionLogRepository(context).recent().size)

        val sqlRepo = SqlExamRepository.getInstance(context)
        assertEquals(1, sqlRepo.getAllExams().first().count { it.id == exam.id })
        assertTrue(!context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .contains("pending_exam_save_v1"))
        sqlRepo.deleteExam(exam.id)
    }

    @Test
    fun corruptCompletedExamLedgerBlocksNewOutboxWithoutOverwritingLedger() = runBlocking {
        val timer = FocusSessionRepository(context)
        val examSession = ExamSessionRepository(context)
        timer.restoreSession(durationMinutes = 60, elapsedMs = 0L, running = false)
        examSession.recordSplit("Matematik · Limit")
        timer.restoreSession(durationMinutes = 60, elapsedMs = 60_000L, running = false)

        val sessionPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        val corrupt = "{broken-completed-exam-ledger"
        sessionPrefs.edit().putString("completed_exam_save_ids_v1", corrupt).commit()
        val exam = Exam(
            id = System.currentTimeMillis() + 30_000L,
            title = "Corrupt completed ledger test",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            type = ExamType.TYT,
            subjects = listOf(SubjectResult("Matematik", 20, 0, 0, 20))
        )

        val result = examSession.saveExamAndJournal(exam)

        assertEquals(FocusSessionRepository.SaveResult.JournalError::class.java, result::class.java)
        assertEquals(corrupt, sessionPrefs.getString("completed_exam_save_ids_v1", null))
        assertTrue(!sessionPrefs.contains("pending_exam_save_v1"))
        assertEquals(60_000L, timer.snapshot().elapsedMs)
    }

}
