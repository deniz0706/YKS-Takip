package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ProductivityLogRepositoryTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun addingSameStableSessionIdTwiceDoesNotDuplicateProductivityEntry() {
        val repository = ProductivityLogRepository(context)
        val startedAt = System.currentTimeMillis() - 180_000L

        assertTrue(repository.add(startedAt, 120_000L, 7, "focus:stable-1"))
        assertTrue(repository.add(startedAt, 120_000L, 7, "focus:stable-1"))

        assertEquals(1, repository.recent().size)
        assertEquals(7, repository.recent().single().questionCount)
    }

    @Test
    fun malformedHistoryBlocksWritesAndPreservesOriginalPayload() {
        val prefs = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
        prefs.edit().putString("sessions", "{broken-json").commit()
        val repository = ProductivityLogRepository(context)

        assertFalse(repository.add(System.currentTimeMillis() - 120_000L, 120_000L, 3, "focus:corrupt"))
        assertTrue(repository.recent().isEmpty())
        assertEquals("{broken-json", prefs.getString("sessions", null))
    }

    @Test
    fun appendsNewIdempotentEntryWithoutDroppingLegacyRecords() {
        val prefs = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
        val legacy = """[{"date":"2026-12-16","dayOfWeek":4,"startHour":9,"durationMinutes":35,"questionCount":12}]"""
        prefs.edit().putString("sessions", legacy).commit()
        val repository = ProductivityLogRepository(context)

        assertTrue(repository.add(System.currentTimeMillis() - 120_000L, 120_000L, 2, "focus:new"))
        assertEquals(2, repository.recent().size)
        assertEquals(35, repository.recent().first().durationMinutes)
    }

    @Test
    fun failedProductivityWriteKeepsFocusSegmentAvailableForRetry() {
        val now = System.currentTimeMillis()
        context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
            .edit().putString("sessions", "not-json").commit()
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
            .edit()
            .putInt("duration", 25)
            .putLong("accumulated", 60_000L)
            .putLong("started_at", now - 120_000L)
            .putString("segment_date", java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(now - 120_000L)))
            .putInt("questions_at_start", 0)
            .commit()

        val result = FocusSessionRepository(context).saveToToday()

        assertTrue(result === FocusSessionRepository.SaveResult.JournalError)
        val timerPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        assertEquals(0L, timerPrefs.getLong("started_at", 0L))
        assertTrue(timerPrefs.getString("pending_productivity_segment_id", null) != null)
        assertTrue(timerPrefs.getLong("accumulated", 0L) >= 180_000L)
        assertTrue(timerPrefs.getLong("accumulated", 0L) < 185_000L)
        assertTrue(timerPrefs.getLong("pending_productivity_duration", 0L) >= 120_000L)
        assertTrue(timerPrefs.getLong("pending_productivity_duration", 0L) < 125_000L)

        // Repair the ledger and retry after the original active timer has been paused.
        context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
            .edit().putString("sessions", "[]").commit()
        val retried = FocusSessionRepository(context).saveToToday()

        assertTrue(retried is FocusSessionRepository.SaveResult.Saved)
        assertEquals(1, ProductivityLogRepository(context).recent().size)
        assertEquals(0L, timerPrefs.getLong("pending_productivity_duration", 0L))
        assertEquals(0L, timerPrefs.getLong("accumulated", 0L))
    }
    @Test
    fun explicitDiscardPreservesPendingProductivityUntilLedgerCanBeRepaired() {
        val ledger = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
        ledger.edit().putString("sessions", "not-json").commit()
        val prefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("accumulated", 180_000L)
            .putString("pending_productivity_segment_id", "focus:pending")
            .putLong("pending_productivity_started_at", System.currentTimeMillis() - 180_000L)
            .putLong("pending_productivity_duration", 180_000L)
            .putInt("pending_productivity_questions", 4)
            .commit()

        val repository = FocusSessionRepository(context)
        repository.discard()

        assertEquals("focus:pending", prefs.getString("pending_productivity_segment_id", null))
        assertEquals(0L, prefs.getLong("accumulated", 0L))
        repository.start()
        assertEquals(0L, prefs.getLong("started_at", 0L))
        assertEquals("focus:pending", prefs.getString("pending_productivity_segment_id", null))

        ledger.edit().putString("sessions", "[]").commit()
        repository.start()
        assertTrue(prefs.getLong("started_at", 0L) > 0L)
        assertEquals(1, ProductivityLogRepository(context).recent().size)
        assertEquals(null, prefs.getString("pending_productivity_segment_id", null))
    }
    @Test
    fun countdownProductivityDurationDoesNotExceedConfiguredTimerTarget() {
        val now = System.currentTimeMillis()
        context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
            .edit()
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

        val saved = ProductivityLogRepository(context).recent().single()
        assertEquals(25, saved.durationMinutes)
    }

}
