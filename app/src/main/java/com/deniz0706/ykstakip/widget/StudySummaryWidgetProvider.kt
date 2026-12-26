package com.deniz0706.ykstakip.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.deniz0706.ykstakip.R
import com.deniz0706.ykstakip.data.StudyRepository
import com.deniz0706.ykstakip.data.AppSettings
import com.deniz0706.ykstakip.data.repository.SqlExamRepository
import com.deniz0706.ykstakip.domain.model.ExamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.deniz0706.ykstakip.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Lightweight home-screen snapshot backed by the existing study repository. */
class StudySummaryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refreshBroadcast(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refreshBroadcast(context)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        refreshBroadcast(context)
    }

    private fun refreshBroadcast(context: Context) {
        val pending = goAsync()
        worker.execute {
            try { runCatching { refresh(context) } } finally { pending?.finish() }
        }
    }

    companion object {
        internal val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

        fun updateAll(context: Context) {
            val app = context.applicationContext
            worker.execute { runCatching { refresh(app) } }
        }

        internal fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val component = ComponentName(app, StudySummaryWidgetProvider::class.java)
            manager.getAppWidgetIds(component).forEach { updateWidget(app, manager, it) }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val day = StudyRepository(context).get(today)
            val questions = day?.questionCount ?: 0
            val minutes = day?.studyMinutes ?: 0
            val goal = AppSettings.getDailyGoal(context)
            val dailyMinutesGoal = AppSettings.getDailyStudyGoalHours(context) * 60
            val targetNet = AppSettings.getTargetNet(context, ExamType.TYT)
            val latestTytNet = runCatching {
                runBlocking(Dispatchers.IO) {
                    SqlExamRepository.getInstance(context).getAllExams().first()
                        .filter { it.type == ExamType.TYT }
                        .maxByOrNull { it.date }?.totalNet
                }
            }.getOrNull()
            val baseDateLabel = SimpleDateFormat("d MMMM", Locale("tr", "TR")).format(Date())
            val daysLeft = AppSettings.getExamDateMillis(context)?.let { millis ->
                runCatching {
                    val examDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                    ChronoUnit.DAYS.between(java.time.LocalDate.now(), examDate).coerceAtLeast(0)
                }.getOrNull()
            }
            val dateLabel = if (daysLeft != null) "$baseDateLabel · YKS'ye $daysLeft gün" else baseDateLabel
            val timeLabel = if (minutes >= 60) {
                "${minutes / 60} sa ${minutes % 60} dk çalışma"
            } else "$minutes dk çalışma"
            val netPace = if (daysLeft != null && daysLeft > 0 && targetNet != null && latestTytNet != null) {
                ((targetNet.toDouble() - latestTytNet).coerceAtLeast(0.0) / daysLeft.toDouble())
            } else null
            val paceLabel = buildList {
                if (netPace != null) add("+${String.format(Locale("tr", "TR"), "%.2f", netPace)} net/gün")
                if (goal != null && goal > 0) add("$goal soru/gün")
                add("$dailyMinutesGoal dk çalışma hedefi")
            }.joinToString(" · ")

            val timer = com.deniz0706.ykstakip.data.FocusSessionRepository(context).snapshot()
            val height = manager.getAppWidgetOptions(widgetId).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val compact = height < 285
            val views = RemoteViews(context.packageName, R.layout.widget_study_summary).apply {
                listOf(R.id.widget_date, R.id.widget_goal, R.id.widget_pace, R.id.widget_brand, R.id.widget_minutes).forEach {
                    setViewVisibility(it, if (compact) android.view.View.GONE else android.view.View.VISIBLE)
                }
                setTextViewTextSize(R.id.widget_questions, android.util.TypedValue.COMPLEX_UNIT_SP, if (compact) 18f else 30f)
                val activeCountdown = !timer.stopwatch && (timer.running || timer.elapsedMs > 0L)
                val (label, action) = when {
                    activeCountdown || timer.limitReached -> "Seansa git" to null
                    timer.running -> "Duraklat" to StudySummaryWidgetActions.PAUSE
                    timer.elapsedMs > 0L -> "Devam et" to StudySummaryWidgetActions.RESUME
                    else -> "Başlat" to StudySummaryWidgetActions.START
                }
                setTextViewText(R.id.widget_toggle, label)
                val study = PendingIntent.getActivity(context, 30,
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse("yks://study"), context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                setOnClickPendingIntent(R.id.widget_toggle, if (action == null) study else PendingIntent.getBroadcast(
                    context, 31, Intent(context, StudySummaryWidgetActionReceiver::class.java).setAction(action),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                setOnClickPendingIntent(R.id.widget_time, study)
                setChronometer(R.id.widget_time, android.os.SystemClock.elapsedRealtime() - timer.elapsedMs,
                    null, timer.running && timer.stopwatch)
                setTextViewText(R.id.widget_date, "BUGÜN · $dateLabel")
                setTextViewText(R.id.widget_questions, questions.toString())
                setTextViewText(R.id.widget_minutes, timeLabel)
                setTextViewText(R.id.widget_pace, paceLabel)
                setTextViewText(
                    R.id.widget_goal,
                    if (goal != null && goal > 0) "Hedef: $questions / $goal soru"
                    else "Günlük hedef belirle"
                )
                val openApp = PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_root, openApp)
                val add10 = PendingIntent.getBroadcast(
                    context, 10, Intent(context, StudySummaryWidgetActionReceiver::class.java)
                        .setAction(StudySummaryWidgetActions.ADD_10),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val add25 = PendingIntent.getBroadcast(
                    context, 25, Intent(context, StudySummaryWidgetActionReceiver::class.java)
                        .setAction(StudySummaryWidgetActions.ADD_25),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_add_10, add10)
                setOnClickPendingIntent(R.id.widget_add_25, add25)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
