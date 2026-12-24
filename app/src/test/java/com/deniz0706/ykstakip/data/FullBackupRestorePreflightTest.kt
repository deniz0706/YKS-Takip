package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FullBackupRestorePreflightTest {
    private lateinit var context: Context
    private lateinit var examPrefs: android.content.SharedPreferences
    private lateinit var focusPrefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        examPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        focusPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        examPrefs.edit().clear().commit()
        focusPrefs.edit().clear().commit()
    }

    @Test
    fun pendingExamSaveBlocksRestoreWithoutChangingPreferences() {
        examPrefs.edit().putString("pending_exam_save_v1", "pending-payload").commit()
        val beforeExam = examPrefs.all.toMap()
        val beforeFocus = focusPrefs.all.toMap()

        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        assertEquals(beforeExam, examPrefs.all)
        assertEquals(beforeFocus, focusPrefs.all)
    }

    @Test
    fun everyPendingFocusOperationKeyBlocksRestore() {
        val keys = listOf(
            "save_operation_id",
            "save_operation_date",
            "pending_productivity_segment_id",
            "pending_productivity_started_at",
            "pending_productivity_duration",
            "pending_productivity_questions",
            "segment_id",
            "segment_date",
            "questions_at_start"
        )

        keys.forEach { key ->
            focusPrefs.edit().clear().putString(key, "pending").commit()
            assertThrows("Expected $key to block restore", IOException::class.java) {
                FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
            }
        }
    }

    @Test
    fun positiveStartedAtAndAccumulatedBlockRestore() {
        focusPrefs.edit().clear().putLong("started_at", 1234L).commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        focusPrefs.edit().clear().putLong("accumulated", 1L).commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }
    }

    @Test
    fun malformedTimerNumbersFailClosed() {
        focusPrefs.edit().putString("started_at", "not-a-long").commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        focusPrefs.edit().clear().putString("accumulated", "unknown").commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }
    }

    @Test
    fun idleConfiguredTimerIsAllowedAndPreferencesRemainUnchanged() {
        focusPrefs.edit()
            .putInt("duration", 45)
            .putBoolean("stopwatch_mode", false)
            .putLong("started_at", 0L)
            .putLong("accumulated", 0L)
            .putLong("carry_ms", 12_000L)
            .commit()
        val before = focusPrefs.all.toMap()

        FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)

        assertEquals(before, focusPrefs.all)
    }

    @Test
    fun emptyDestinationIsAllowed() {
        FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        assertTrue(examPrefs.all.isEmpty())
        assertTrue(focusPrefs.all.isEmpty())
    }
}
