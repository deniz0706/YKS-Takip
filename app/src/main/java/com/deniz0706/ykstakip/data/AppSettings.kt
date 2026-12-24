package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.widget.StudySummaryWidgetProvider

object AppSettings {
    private const val PREFS = "yks_takip_prefs"
    private const val KEY_TARGET_TYT = "target_net_tyt"
    private const val KEY_TARGET_AYT = "target_net_ayt"
    private const val KEY_EXAM_DATE = "yks_exam_date_millis" // yyyy-MM-dd formatında epoch millis
    private const val KEY_DAILY_GOAL = "daily_question_goal"
    private const val KEY_DAILY_STUDY_GOAL_HOURS = "daily_study_goal_hours"
    private const val KEY_OBP = "obp"
    private const val KEY_PREVIOUSLY_PLACED = "previously_placed_for_obp"
    private const val KEY_LEARNING_FIELD = "learning_ayt_field"
    private const val KEY_AI_BASE_URL = "ai_base_url"
    private const val KEY_AI_MODEL = "ai_model"

    fun getLearningField(context: Context): AytField =
        runCatching {
            AytField.valueOf(prefs(context).getString(KEY_LEARNING_FIELD, "SAYISAL") ?: "SAYISAL")
        }.getOrDefault(AytField.SAYISAL)

    fun setLearningField(context: Context, field: AytField) {
        prefs(context).edit().putString(KEY_LEARNING_FIELD, field.name).apply()
    }

    private const val DEFAULT_AI_BASE_URL = "https://integrate.api.nvidia.com/v1"
    private const val DEFAULT_AI_MODEL = "mistralai/mistral-large-4-1t-a52b"

    // Provider endpoint and model are product defaults, not user-configurable settings.
    // Keep the setters for compatibility with existing call sites, but always persist
    // the supported built-in values so legacy custom values cannot break AI Coach.
    fun getAiBaseUrl(context: Context): String = DEFAULT_AI_BASE_URL
    fun setAiBaseUrl(context: Context, value: String) {
        prefs(context).edit().putString(KEY_AI_BASE_URL, DEFAULT_AI_BASE_URL).apply()
    }

    fun getAiModel(context: Context): String = DEFAULT_AI_MODEL
    fun setAiModel(context: Context, value: String) {
        prefs(context).edit().putString(KEY_AI_MODEL, DEFAULT_AI_MODEL).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getTargetNet(context: Context, type: ExamType): Float? {
        val key = if (type == ExamType.TYT) KEY_TARGET_TYT else KEY_TARGET_AYT
        val v = prefs(context).getFloat(key, -1f)
        return if (v < 0f) null else v
    }

    fun setTargetNet(context: Context, type: ExamType, value: Float?) {
        val key = if (type == ExamType.TYT) KEY_TARGET_TYT else KEY_TARGET_AYT
        prefs(context).edit().apply {
            if (value == null) remove(key) else putFloat(key, value)
        }.apply()
    }

    fun getExamDateMillis(context: Context): Long? {
        val v = prefs(context).getLong(KEY_EXAM_DATE, -1L)
        return if (v < 0L) null else v
    }

    fun setExamDateMillis(context: Context, millis: Long?) {
        prefs(context).edit().apply {
            if (millis == null) remove(KEY_EXAM_DATE) else putLong(KEY_EXAM_DATE, millis)
        }.apply()
    }

    fun getDailyGoal(context: Context): Int? {
        val v = prefs(context).getInt(KEY_DAILY_GOAL, -1)
        return if (v < 0) null else v
    }

    fun setDailyGoal(context: Context, value: Int?) {
        prefs(context).edit().apply {
            if (value == null) remove(KEY_DAILY_GOAL) else putInt(KEY_DAILY_GOAL, value)
        }.apply()
        StudySummaryWidgetProvider.updateAll(context)
    }

    /** Daily study-time target in hours; defaults to a 16-hour daily scale. */
    fun getDailyStudyGoalHours(context: Context): Int =
        prefs(context).getInt(KEY_DAILY_STUDY_GOAL_HOURS, 16).coerceIn(1, 16)

    fun setDailyStudyGoalHours(context: Context, value: Int) {
        require(value in 1..16) { "Günlük çalışma hedefi 1–16 saat arasında olmalı." }
        prefs(context).edit().putInt(KEY_DAILY_STUDY_GOAL_HOURS, value).apply()
        StudySummaryWidgetProvider.updateAll(context)
    }

    /** Whether the candidate was placed in a higher-education program in the previous year. */
    fun getPreviouslyPlaced(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PREVIOUSLY_PLACED, false)

    fun setPreviouslyPlaced(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_PREVIOUSLY_PLACED, value).apply()
    }

    fun getObp(context: Context): Float? {
        val v = prefs(context).getFloat(KEY_OBP, -1f)
        return if (v < 0f) null else v
    }

    fun setObp(context: Context, value: Float?) {
        require(value == null || (value.isFinite() && value in 0f..100f)) {
            "OBP 0–100 aralığında olmalı."
        }
        prefs(context).edit().apply {
            if (value == null) {
                remove(KEY_OBP)
            } else {
                putFloat(KEY_OBP, value)
            }
        }.apply()
    }
}
