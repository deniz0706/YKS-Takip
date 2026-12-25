package com.deniz0706.ykstakip

import android.app.Application
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.deniz0706.ykstakip.data.LegacyDataMigrator
import com.deniz0706.ykstakip.data.ThemeManager
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class YksApp : Application() {
    /** Requests must outlive individual screens; the OS may still stop the process. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        // Appearance is non-critical: a bad preference or delegate failure must
        // not prevent the launcher Activity from starting with the system theme.
        try {
            ThemeManager.applySavedTheme(this)
        } catch (error: Exception) {
            Log.e("YksApp", "Saved theme could not be applied; using system appearance.", error)
        }

        // Notifications are intentionally disabled. Clear any queued work and
        // previously posted notifications left by older app versions.
        runCatching { WorkManager.getInstance(this).cancelAllWork() }
        runCatching { NotificationManagerCompat.from(this).cancelAll() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                getSystemService(NotificationManager::class.java).apply {
                    deleteNotificationChannel("learning_review_reminders")
                    deleteNotificationChannel("streak_protection")
                }
            }
        }

        // Migration is also non-critical for rendering the first screen. The
        // migration marker is committed only after every step succeeds, allowing
        // a later launch to retry without silently marking partial data as done.
        try {
            LegacyDataMigrator.migrateIfNeeded(this)
        } catch (error: Exception) {
            Log.e("YksApp", "Legacy data migration failed; app startup will continue.", error)
        }
    }
}
