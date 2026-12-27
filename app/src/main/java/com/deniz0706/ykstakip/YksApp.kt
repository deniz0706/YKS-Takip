package com.deniz0706.ykstakip

import android.app.Application
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.deniz0706.ykstakip.data.LegacyDataMigrator
import com.deniz0706.ykstakip.data.ThemeManager
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class LegacyMigrationState {
    object Running : LegacyMigrationState()
    object Ready : LegacyMigrationState()
    data class Failed(val message: String) : LegacyMigrationState()
}

class YksApp : Application() {
    /** Requests must outlive individual screens; the OS may still stop the process. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _legacyMigrationState =
        MutableStateFlow<LegacyMigrationState>(LegacyMigrationState.Running)
    val legacyMigrationState: StateFlow<LegacyMigrationState> =
        _legacyMigrationState.asStateFlow()

    private var legacyMigrationJob: Job? = null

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

        // A completed migration needs no startup gate. Otherwise it runs on IO while
        // MainActivity displays a loading/error state instead of reading partial data.
        if (runCatching { LegacyDataMigrator.isMigrationComplete(this) }.getOrDefault(false)) {
            _legacyMigrationState.value = LegacyMigrationState.Ready
        } else {
            retryLegacyDataMigration()
        }
    }

    /** Retry is safe after failure or process recreation; inserts are idempotent. */
    fun retryLegacyDataMigration() {
        if (legacyMigrationJob?.isActive == true) return

        legacyMigrationJob = applicationScope.launch {
            _legacyMigrationState.value = LegacyMigrationState.Running
            try {
                LegacyDataMigrator.migrateIfNeeded(this@YksApp)
                _legacyMigrationState.value = LegacyMigrationState.Ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("YksApp", "Legacy data migration failed; original data was preserved.", error)
                _legacyMigrationState.value = LegacyMigrationState.Failed(
                    error.message ?: "Eski veriler güvenli şekilde aktarılamadı."
                )
            }
        }
    }
}
