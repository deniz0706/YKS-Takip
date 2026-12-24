package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.domain.model.StudyDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class StudySessionSaveIdempotencyTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var repository: StudyRepository

    @Before
    fun setUp() {
        prefs = context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        repository = StudyRepository(context)
    }

    @Test
    fun retryWithSameOperationIdDoesNotDuplicateQuestionsOrMinutes() {
        val first = repository.applySession("2026-12-17", 24, 75, "exam-save:one")
        val retry = repository.applySession("2026-12-17", 24, 75, "exam-save:one")

        assertEquals(StudyRepository.SessionApplyResult.Saved, first)
        assertEquals(StudyRepository.SessionApplyResult.AlreadyApplied, retry)
        val day = repository.get("2026-12-17")!!
        assertEquals(24, day.questionCount)
        assertEquals(75, day.studyMinutes)
    }

    @Test
    fun dailyLimitAppliesQuestionsOnceAndAllowsTimeRetryOnNextDay() {
        repository.save(StudyDay("2026-12-17", 5, 1440))

        val limited = repository.applySession("2026-12-17", 10, 30, "exam-save:limit")

        assertEquals(StudyRepository.SessionApplyResult.DailyLimit, limited)
        val pendingDate = repository.sessionAppliedDate("exam-save:limit")
        assertTrue(
            "Minutes must remain pending after the 1,440-minute cap; date=$pendingDate ledger=" + prefs.getString("applied_session_operations", null),
            pendingDate == null
        )

        val nextDay = repository.applySession("2026-12-18", 10, 30, "exam-save:limit")
        val duplicate = repository.applySession("2026-12-18", 10, 30, "exam-save:limit")
        assertEquals(StudyRepository.SessionApplyResult.Saved, nextDay)
        assertEquals("2026-12-18", repository.sessionAppliedDate("exam-save:limit"))
        assertEquals(StudyRepository.SessionApplyResult.AlreadyApplied, duplicate)
        assertEquals(15, repository.get("2026-12-17")!!.questionCount)
        assertEquals(1440, repository.get("2026-12-17")!!.studyMinutes)
        assertEquals(0, repository.get("2026-12-18")!!.questionCount)
        assertEquals(30, repository.get("2026-12-18")!!.studyMinutes)
    }

    @Test
    fun malformedOperationLedgerBlocksWritesAndPreservesJournal() {
        repository.save(StudyDay("2026-12-17", 12, 90))
        val originalDays = prefs.getString("study_days", null)
        val originalLedger = "{broken"
        prefs.edit().putString("applied_session_operations", originalLedger).commit()
        val guardedRepository = StudyRepository(context)

        assertEquals(
            StudyRepository.SessionApplyResult.JournalError,
            guardedRepository.applySession("2026-12-17", 8, 20, "exam-save:corrupt")
        )
        assertEquals(originalDays, prefs.getString("study_days", null))
        assertEquals(originalLedger, prefs.getString("applied_session_operations", null))
    }
    @Test
    fun appliedMinuteStageWithoutItsDateBlocksWritesAndPreservesLedger() {
        repository.save(StudyDay("2026-12-17", 12, 90))
        val originalDays = prefs.getString("study_days", null)
        val malformedLedger = """[{"id":"exam-save:missing-date","questionsApplied":true,"minutesApplied":true}]"""
        prefs.edit().putString("applied_session_operations", malformedLedger).commit()

        assertEquals(
            StudyRepository.SessionApplyResult.JournalError,
            StudyRepository(context).applySession("2026-12-18", 0, 0, "exam-save:missing-date")
        )
        assertEquals(originalDays, prefs.getString("study_days", null))
        assertEquals(malformedLedger, prefs.getString("applied_session_operations", null))
    }

    @Test
    fun concurrentRetriesAcrossRepositoryInstancesApplyDailyTotalsOnce() {
        val first = StudyRepository(context)
        val second = StudyRepository(context)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val saved = AtomicInteger(0)
        val alreadyApplied = AtomicInteger(0)

        val workers = listOf(first, second).map { repository ->
            Thread {
                ready.countDown()
                if (start.await(5, TimeUnit.SECONDS)) {
                    when (repository.applySession("2026-12-17", 24, 75, "exam-save:parallel")) {
                        StudyRepository.SessionApplyResult.Saved -> saved.incrementAndGet()
                        StudyRepository.SessionApplyResult.AlreadyApplied -> alreadyApplied.incrementAndGet()
                        else -> Unit
                    }
                }
            }.apply { start() }
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS))
        start.countDown()
        workers.forEach { it.join(5_000) }

        assertEquals(1, saved.get())
        assertEquals(1, alreadyApplied.get())
        assertEquals(24, repository.get("2026-12-17")!!.questionCount)
        assertEquals(75, repository.get("2026-12-17")!!.studyMinutes)
    }

    @Test
    fun malformedOperationStageFieldsBlockWritesAndPreserveJournal() {
        repository.save(StudyDay("2026-12-17", 12, 90))
        val originalDays = prefs.getString("study_days", null)
        val malformedLedger = """[{"id":"exam-save:bad","questionsApplied":"yes","minutesApplied":false}]"""
        prefs.edit().putString("applied_session_operations", malformedLedger).commit()
        val guardedRepository = StudyRepository(context)

        assertEquals(
            StudyRepository.SessionApplyResult.JournalError,
            guardedRepository.applySession("2026-12-17", 8, 20, "exam-save:bad")
        )
        assertEquals(originalDays, prefs.getString("study_days", null))
        assertEquals(malformedLedger, prefs.getString("applied_session_operations", null))
    }

}
