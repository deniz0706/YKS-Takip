package com.deniz0706.ykstakip.data

import android.content.Context
import android.content.SharedPreferences
import java.io.IOException

/**
 * Read-only guard for merge-only full-backup restore.
 *
 * Pending operation payloads and their replay ledgers are intentionally not part
 * of the archive. Combining them with imported business data can replay work.
 */
internal object FullBackupRestorePreflight {
    private const val EXAM_PREFS = "yks_exam_session_v1"
    private const val FOCUS_PREFS = "yks_focus_session"

    private val pendingFocusKeys = setOf(
        "save_operation_id",
        "save_operation_date",
        "save_operation_carry_date",
        "save_operation_carry_ms",
        "pending_productivity_segment_id",
        "pending_productivity_started_at",
        "pending_productivity_duration",
        "pending_productivity_questions",
        "segment_id",
        "segment_date",
        "questions_at_start"
    )

    private const val BLOCKED_MESSAGE =
        "Bu cihazda henüz tamamlanmamış bir çalışma veya sınav kaydı var. " +
        "Önce uygulamadaki oturumu kaydedip tamamlayın, ardından yedeği yeniden içe aktarın."

    /**
     * Checks raw destination preferences only. Do not replace this with repository
     * calls: repository initialization can migrate, flush, or replay pending work.
     */
    @Throws(IOException::class)
    fun ensureNoPendingSessionOperations(context: Context) {
        val app = context.applicationContext
        val exam = app.getSharedPreferences(EXAM_PREFS, Context.MODE_PRIVATE)
        if (exam.contains("pending_exam_save_v1")) {
            throw IOException(BLOCKED_MESSAGE)
        }

        val focus = app.getSharedPreferences(FOCUS_PREFS, Context.MODE_PRIVATE)
        if (pendingFocusKeys.any(focus::contains) ||
            hasPositiveLongOrMalformedValue(focus, "started_at") ||
            hasPositiveLongOrMalformedValue(focus, "accumulated")
        ) {
            throw IOException(BLOCKED_MESSAGE)
        }
    }

    /**
     * A missing key or a well-typed zero/negative value is not active work.
     * Unexpected value types fail closed rather than risk ignoring corrupted state.
     */
    private fun hasPositiveLongOrMalformedValue(prefs: SharedPreferences, key: String): Boolean {
        if (!prefs.contains(key)) return false
        return when (val value = prefs.all[key]) {
            is Long -> value > 0L
            is Int -> value > 0
            else -> true
        }
    }
}
