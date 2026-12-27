package com.deniz0706.ykstakip.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.deniz0706.ykstakip.data.StudyRepository
import com.deniz0706.ykstakip.data.FocusSessionRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Private receiver for the widget's state-changing shortcuts. */
internal object StudySummaryWidgetActions {
    const val START = "com.deniz0706.ykstakip.widget.START"
    const val PAUSE = "com.deniz0706.ykstakip.widget.PAUSE"
    const val RESUME = "com.deniz0706.ykstakip.widget.RESUME"
    const val ADD_10 = "com.deniz0706.ykstakip.widget.ADD_10"
    const val ADD_25 = "com.deniz0706.ykstakip.widget.ADD_25"
}

class StudySummaryWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        val work = Runnable {
            try {
                runCatching { applyAction(context.applicationContext, action) }
            } finally {
                pending?.finish()
            }
        }
        if (pending == null) work.run() else StudySummaryWidgetProvider.worker.execute(work)
    }

    private fun applyAction(context: Context, action: String) {
        when (action) {
            StudySummaryWidgetActions.ADD_10, StudySummaryWidgetActions.ADD_25 -> {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                StudyRepository(context).addQuestions(today, if (action == StudySummaryWidgetActions.ADD_10) 10 else 25)
            }
            StudySummaryWidgetActions.START, StudySummaryWidgetActions.PAUSE, StudySummaryWidgetActions.RESUME -> {
                val exam = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
                if (exam.contains("pending_exam_save_v1") ||
                    (!exam.getBoolean("shared_timer_migrated", false) &&
                        (exam.getLong("elapsed", 0) > 0 || exam.getLong("started_at", 0) > 0))) return
                val timer = FocusSessionRepository(context)
                when (action) {
                    StudySummaryWidgetActions.START -> timer.controlStopwatch(FocusSessionRepository.Command.Start)
                    StudySummaryWidgetActions.PAUSE -> timer.controlStopwatch(FocusSessionRepository.Command.Pause)
                    else -> timer.controlStopwatch(FocusSessionRepository.Command.Resume)
                }
                StudySummaryWidgetProvider.refresh(context)
            }
        }
    }
}
