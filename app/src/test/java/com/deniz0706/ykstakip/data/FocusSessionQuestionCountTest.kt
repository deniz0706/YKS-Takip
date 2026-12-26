package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.deniz0706.ykstakip.domain.model.StudyDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FocusSessionQuestionCountTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun recordsExamQuestionsWhenNoFocusTimeWasStarted() {
        val repository = FocusSessionRepository(context)

        val result = repository.saveToToday(questionCount = 12)

        assertTrue(result is FocusSessionRepository.SaveResult.Saved)
        assertEquals(12, StudyRepository(context).get(LocalDate.now().toString())?.questionCount)
    }

    @Test
    fun recordsExamQuestionsEvenWhenDailyStudyTimeLimitIsReached() {
        val today = LocalDate.now().toString()
        StudyRepository(context).save(StudyDay(today, questionCount = 3, studyMinutes = 1440))
        val repository = FocusSessionRepository(context)
        repository.restoreSession(
            durationMinutes = 25,
            elapsedMs = 25L * 60_000L,
            running = false
        )

        val result = repository.saveToToday(questionCount = 12)

        assertTrue(result === FocusSessionRepository.SaveResult.DailyLimit)
        assertEquals(15, StudyRepository(context).get(today)?.questionCount)
        assertEquals(25L * 60_000L, repository.snapshot().elapsedMs)
    }

    @Test
    fun manualTimeSaveReturnsJournalErrorForUnreadableHistory() {
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
            .edit().putString("study_days", "not-json").commit()
        val repository = FocusSessionRepository(context)

        val result = repository.addManualMinutes(30)

        assertTrue(result === FocusSessionRepository.SaveResult.JournalError)
    }

    @Test
    fun unreadableStudyHistoryDoesNotThrowOrPretendQuestionsWereSaved() {
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
            .edit().putString("study_days", "not-json").commit()
        val repository = FocusSessionRepository(context)

        val result = repository.saveToToday(questionCount = 12)

        assertTrue(result === FocusSessionRepository.SaveResult.JournalError)
    }

    @Test fun emptySaveDoesNotBlockSubsequentSessions() {
        val store = FocusSessionRepository(context)
        assertEquals(FocusSessionRepository.SaveResult.NoTime, store.saveToToday())
        assertTrue(!store.hasPendingDailySaveOperation())
        assertTrue(store.start().running)
    }

    @Test fun concurrentQuestionUpdatesPreserveTimeAndEstimatedFlag() {
        val day = LocalDate.now().toString()
        val store = StudyRepository(context)
        store.save(StudyDay(day, 1, 13, estimated = true))
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
        try {
            val tasks = List(12) { pool.submit { StudyRepository(context).addQuestions(day, 10) } }
            tasks.forEach { it.get() }
            assertEquals(StudyDay(day, 121, 13, estimated = true), store.get(day))
        } finally {
            pool.shutdownNow()
        }
    }
}
