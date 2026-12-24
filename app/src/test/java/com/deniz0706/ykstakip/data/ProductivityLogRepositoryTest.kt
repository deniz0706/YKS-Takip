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
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class ProductivityLogRepositoryTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        prefs = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
        listOf("yks_productivity_sessions", "yks_focus_session", "yks_takip_study")
            .forEach { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            }
    }

    @Test
    fun sameSessionIdDoesNotDuplicateProductivityHistory() {
        val repository = ProductivityLogRepository(context)
        val start = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 17)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis

        assertTrue(repository.add(start, 120_000L, 8, "focus-segment:stable"))
        assertTrue(ProductivityLogRepository(context).add(start, 120_000L, 8, "focus-segment:stable"))

        assertEquals(1, ProductivityLogRepository(context).recent().size)
        assertEquals(2, ProductivityLogRepository(context).recent().single().durationMinutes)
    }

    @Test
    fun malformedProductivityHistoryBlocksWritesAndPreservesPayload() {
        val original = "{corrupt-productivity"
        prefs.edit().putString("sessions", original).commit()
        val repository = ProductivityLogRepository(context)

        assertTrue(repository.recent().isEmpty())
        assertFalse(repository.add(System.currentTimeMillis() - 120_000L, 120_000L, 2, "focus:corrupt"))
        assertEquals(original, prefs.getString("sessions", null))
    }

    @Test
    fun focusPausePersistsFailedProductivityWriteAndRetriesBeforeDailySave() {
        val original = "{corrupt-productivity"
        prefs.edit().putString("sessions", original).commit()
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE).edit().clear().commit()
        val timerPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(now))
        timerPrefs.edit().clear()
            .putInt("duration", 60)
            .putLong("accumulated", 0L)
            .putLong("started_at", now - 120_000L)
            .putString("segment_date", today)
            .putInt("questions_at_start", 0)
            .putString("segment_id", "focus-segment:retry")
            .commit()
        val repository = FocusSessionRepository(context)

        repository.pause()

        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
        assertEquals("focus-segment:retry",
            timerPrefs.getString("pending_productivity_segment_id", null))
        assertEquals(original, prefs.getString("sessions", null))
        assertTrue(repository.saveToToday(5) is FocusSessionRepository.SaveResult.JournalError)

        prefs.edit().putString("sessions", "[]").commit()
        val retry = FocusSessionRepository(context).saveToToday(5)

        assertTrue(retry is FocusSessionRepository.SaveResult.Saved)
        assertEquals(null, timerPrefs.getString("pending_productivity_segment_id", null))
        assertEquals(1, ProductivityLogRepository(context).recent().size)
        assertEquals(5, StudyRepository(context).get(today)!!.questionCount)
        assertEquals(2, StudyRepository(context).get(today)!!.studyMinutes)
    }
    @Test
    fun dailyLimitPartialSaveBlocksTimerReuseUntilPendingMinutesAreRetried() {
        val study = StudyRepository(context)
        val timerPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(now))
        val yesterdayCalendar = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(yesterdayCalendar.time)
        study.save(StudyDay(today, questionCount = 0, studyMinutes = 1440))
        timerPrefs.edit().clear()
            .putInt("duration", 60)
            .putBoolean("stopwatch_mode", false)
            .putLong("accumulated", 0L)
            .putLong("started_at", now - 120_000L)
            .putString("segment_date", today)
            .putInt("questions_at_start", 0)
            .putString("segment_id", "focus:daily-limit-pending")
            .commit()

        val timer = FocusSessionRepository(context)
        assertTrue(timer.saveToToday(5) is FocusSessionRepository.SaveResult.DailyLimit)
        assertTrue(timer.hasPendingDailySaveOperation())

        timer.start()
        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
        assertFalse(runCatching { timer.discard() }.isSuccess)
        assertFalse(runCatching { timer.chooseDuration(45) }.isSuccess)

        // Model the next calendar day: yesterday retains the already-applied
        // question stage; today's time stage can now be committed.
        study.save(StudyDay(yesterday, questionCount = 5, studyMinutes = 1440))
        study.save(StudyDay(today, questionCount = 0, studyMinutes = 0))
        timerPrefs.edit().putString("save_operation_date", yesterday).commit()

        assertTrue(timer.saveToToday(5) is FocusSessionRepository.SaveResult.Saved)
        assertFalse(timer.hasPendingDailySaveOperation())
        assertEquals(5, study.get(yesterday)!!.questionCount)
        assertEquals(0, study.get(today)!!.questionCount)
        assertEquals(2, study.get(today)!!.studyMinutes)
        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
    }

    @Test
    fun addingNewSessionPreservesLegacyProductivityRecords() {
        val legacy = """[{"date":"2026-12-16","dayOfWeek":4,"startHour":9,"durationMinutes":35,"questionCount":12}]"""
        prefs.edit().putString("sessions", legacy).commit()

        assertTrue(ProductivityLogRepository(context).add(
            System.currentTimeMillis() - 120_000L, 120_000L, 2, "focus:legacy-preserved"
        ))

        val sessions = ProductivityLogRepository(context).recent()
        assertEquals(2, sessions.size)
        assertEquals(35, sessions.first().durationMinutes)
        assertEquals(12, sessions.first().questionCount)
        assertEquals(2, sessions.last().durationMinutes)
    }

    @Test
    fun countdownProductivityDurationDoesNotExceedConfiguredTimerTarget() {
        val now = System.currentTimeMillis()
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE).edit().clear()
            .putInt("duration", 25)
            .putBoolean("stopwatch_mode", false)
            .putLong("accumulated", 0L)
            .putLong("started_at", now - 50L * 60_000L)
            .putString("segment_id", "focus:capped-countdown")
            .putString("segment_date", java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(now - 50L * 60_000L)))
            .putInt("questions_at_start", 0)
            .commit()

        FocusSessionRepository(context).pause()

        assertEquals(25, ProductivityLogRepository(context).recent().single().durationMinutes)
    }

    @Test
    fun discardPreservesFailedProductivityOutboxForLaterRetry() {
        val original = "{corrupt-productivity"
        prefs.edit().putString("sessions", original).commit()
        val timerPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(now))
        timerPrefs.edit().clear()
            .putInt("duration", 60)
            .putLong("accumulated", 0L)
            .putLong("started_at", now - 120_000L)
            .putString("segment_date", today)
            .putInt("questions_at_start", 0)
            .putString("segment_id", "focus-segment:discard-retry")
            .commit()

        val repository = FocusSessionRepository(context)
        repository.pause()
        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
        assertEquals("focus-segment:discard-retry",
            timerPrefs.getString("pending_productivity_segment_id", null))

        repository.discard()

        assertEquals("focus-segment:discard-retry",
            timerPrefs.getString("pending_productivity_segment_id", null))
        val pendingDuration = timerPrefs.getLong("pending_productivity_duration", 0L)
        assertTrue("Paused segment duration should retain the elapsed two minutes; actual=$pendingDuration",
            pendingDuration >= 120_000L)
        assertEquals(original, prefs.getString("sessions", null))
    }

    @Test
    fun pendingProductivityOutboxIsFlushedBeforeStartingNextSegment() {
        prefs.edit().putString("sessions", "{corrupt-productivity").commit()
        val timerPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(now))
        timerPrefs.edit().clear()
            .putInt("duration", 60)
            .putLong("accumulated", 0L)
            .putLong("started_at", now - 120_000L)
            .putString("segment_date", today)
            .putInt("questions_at_start", 0)
            .putString("segment_id", "focus-segment:start-retry")
            .commit()

        val repository = FocusSessionRepository(context)
        repository.pause()
        repository.start()
        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
        assertEquals("focus-segment:start-retry",
            timerPrefs.getString("pending_productivity_segment_id", null))

        prefs.edit().putString("sessions", "[]").commit()
        // A new repository instance models process recreation after the corrupt
        // ledger has been repaired; the old instance correctly keeps its write guard.
        FocusSessionRepository(context).start()

        assertTrue(timerPrefs.getLong("started_at", 0L) > 0L)
        assertEquals(null, timerPrefs.getString("pending_productivity_segment_id", null))
        assertEquals(1, ProductivityLogRepository(context).recent().size)
    }

    @Test
    fun concurrentRetriesAcrossRepositoryInstancesAppendOneProductivitySegment() {
        val startAt = System.currentTimeMillis() - 120_000L
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val successes = AtomicInteger(0)
        val repositories = listOf(ProductivityLogRepository(context), ProductivityLogRepository(context))

        val workers = repositories.map { repository ->
            Thread {
                ready.countDown()
                if (start.await(5, TimeUnit.SECONDS) &&
                    repository.add(startAt, 120_000L, 8, "focus-segment:parallel")) {
                    successes.incrementAndGet()
                }
            }.apply { start() }
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS))
        start.countDown()
        workers.forEach { it.join(5_000) }

        assertEquals(2, successes.get())
        assertEquals(1, ProductivityLogRepository(context).recent().size)
    }

}
