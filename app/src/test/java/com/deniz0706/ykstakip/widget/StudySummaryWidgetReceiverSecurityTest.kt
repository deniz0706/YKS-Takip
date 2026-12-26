package com.deniz0706.ykstakip.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.deniz0706.ykstakip.data.StudyRepository
import com.deniz0706.ykstakip.domain.model.StudyDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StudySummaryWidgetReceiverSecurityTest {

    private lateinit var context: Context
    private lateinit var repository: StudyRepository
    private val today: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
            .edit().clear().commit()
        repository = StudyRepository(context)
        repository.save(StudyDay(today, questionCount = 7, studyMinutes = 12))
    }

    @Test fun stateChangingReceiverIsNotExported() {
        val component = ComponentName(context, StudySummaryWidgetActionReceiver::class.java)
        val receiverInfo = context.packageManager.getReceiverInfo(component, 0)
        assertFalse(receiverInfo.exported)
    }

    @Test fun exportedWidgetProviderCannotApplyQuestionMutations() {
        StudySummaryWidgetProvider().onReceive(
            context,
            Intent("com.deniz0706.ykstakip.widget.ADD_25")
        )

        assertEquals(7, repository.get(today)?.questionCount)
    }

    @Test fun corruptStudyHistoryDoesNotCrashOrOverwriteOriginalWidgetData() {
        val preferences = context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
        val corruptValue = "{not-valid-json"
        preferences.edit().putString("study_days", corruptValue).commit()

        StudySummaryWidgetActionReceiver().onReceive(
            context,
            Intent(StudySummaryWidgetActions.ADD_25)
        )

        assertEquals(corruptValue, preferences.getString("study_days", null))
    }

    @Test fun privateWidgetActionReceiverKeepsWidgetShortcutsWorking() {
        StudySummaryWidgetActionReceiver().onReceive(
            context,
            Intent(StudySummaryWidgetActions.ADD_10)
        )

        assertEquals(17, repository.get(today)?.questionCount)
    }

    @Test fun stopwatchCommandsAreExplicitAndCannotReplaceAnExam() {
        val prefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val timer = com.deniz0706.ykstakip.data.FocusSessionRepository(context)
        val receiver = StudySummaryWidgetActionReceiver()
        fun send(action: String) = receiver.onReceive(context, Intent(action))
        send(StudySummaryWidgetActions.START)
        assertEquals(true, timer.snapshot().running)
        val segment = prefs.getString("segment_id", null)
        send(StudySummaryWidgetActions.START)
        assertEquals(segment, prefs.getString("segment_id", null))
        prefs.edit().putLong("started_at", System.currentTimeMillis() - 80_000L).commit()
        send(StudySummaryWidgetActions.PAUSE)
        assertFalse(timer.snapshot().running)
        send(StudySummaryWidgetActions.RESUME)
        assertEquals(true, timer.snapshot().running)
        timer.restoreSession(165, 20_000L, false)
        val before = prefs.all.toMap()
        send(StudySummaryWidgetActions.START)
        send(StudySummaryWidgetActions.RESUME)
        assertEquals(before, prefs.all)
    }

    @Test fun pendingExamBlocksNewWidgetSession() {
        context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
            .edit().putString("pending_exam_save_v1", "pending").commit()
        val prefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        val before = prefs.all.toMap()
        StudySummaryWidgetActionReceiver().onReceive(context, Intent(StudySummaryWidgetActions.START))
        assertEquals(before, prefs.all)
    }
}
