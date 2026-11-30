package com.deniz0706.ykstakip.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.deniz0706.ykstakip.ui.MainActivity
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Daily offline reminder that only fires when yesterday had activity and today has none. */
object StreakProtectionScheduler {
    private const val WORK_PREFIX = "daily-streak-protection-"

    fun scheduleNext(context: Context) {
        val now = java.time.ZonedDateTime.now()
        var next = now.toLocalDate().atTime(20, 30).atZone(ZoneId.systemDefault())
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMillis().coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<StreakProtectionWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_PREFIX + next.toLocalDate(), ExistingWorkPolicy.KEEP, request)
    }
}

class StreakProtectionWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            val today = LocalDate.now()
            val days = StudyRepository(applicationContext).getAll().associateBy { it.date }
            val freezes = StreakFreezeRepository(applicationContext)
            val todayActive = days[today.toString()]?.let {
                it.questionCount > 0 || it.studyMinutes > 0
            } == true
            val todayProtected = freezes.isFrozen(today.toString())
            val yesterdayActive = days[today.minusDays(1).toString()]?.let {
                it.questionCount > 0 || it.studyMinutes > 0
            } == true || freezes.isFrozen(today.minusDays(1).toString())
            if (!todayActive && !todayProtected && yesterdayActive && notificationsAllowed()) {
                createChannel()
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    applicationContext, 7301, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("Serini korumak için son fırsat")
                    .setContentText("Bugün henüz çalışma kaydın yok. Kısa bir tekrar bile yeter.")
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                runCatching { NotificationManagerCompat.from(applicationContext).notify(7301, notification) }
            }
            StreakProtectionScheduler.scheduleNext(applicationContext)
            return Result.success()
        } catch (_: Exception) {
            return Result.retry()
        }
    }

    private fun notificationsAllowed(): Boolean {
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Seri koruma", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Çalışma serin bozulmadan önce akşam hatırlatması."
                }
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "streak_protection"
    }
}
