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
}
