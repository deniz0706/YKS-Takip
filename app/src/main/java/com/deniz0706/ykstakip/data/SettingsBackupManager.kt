package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.ExamType
import org.json.JSONObject

/** Persists and restores user settings (OBP, target nets, exam date, daily goal,
 * AI settings, learning field) so they survive backup/restore. */
object SettingsBackupManager {
    const val SCHEMA = "yks_takip_settings_backup"

    data class Parsed(
        val obp: Float?,
        val targetNetTyt: Float?,
        val targetNetAyt: Float?,
        val examDateMillis: Long?,
        val dailyGoal: Int?,
        val dailyStudyGoalHours: Int?,
        val learningField: AytField?,
        val aiBaseUrl: String?,
        val aiModel: String?
    )

    /** Exports all mutable user settings to a JSON string. */
    fun exportJson(context: Context): String {
        return JSONObject().apply {
            put("schema", SCHEMA)
            put("version", 1)
            put("previouslyPlaced", AppSettings.getPreviouslyPlaced(context))
            put("obp", AppSettings.getObp(context))
            put("target_net_tyt", AppSettings.getTargetNet(context, ExamType.TYT))
            put("target_net_ayt", AppSettings.getTargetNet(context, ExamType.AYT))
            put("exam_date_millis", AppSettings.getExamDateMillis(context))
            put("daily_goal", AppSettings.getDailyGoal(context))
            put("daily_study_goal_hours", AppSettings.getDailyStudyGoalHours(context))
            put("learning_field", AppSettings.getLearningField(context).name)
            put("ai_base_url", AppSettings.getAiBaseUrl(context))
            put("ai_model", AppSettings.getAiModel(context))
        }.toString(2)
    }

    /** Imports settings from JSON, applying each present field to SharedPreferences. */
    fun importJson(context: Context, raw: String): Parsed {
        val obj = JSONObject(raw)
        require(obj.optString("schema") == SCHEMA) { "Bu ayarlar yedeği değil." }
        require(obj.optInt("version") == 1) { "Bilinmeyen ayarlar yedek sürümü." }

        // Validate the complete payload before applying any setting. Older backups
        // may encode OBP as a numeric string, so keep accepting that representation.
        val previouslyPlaced = if (obj.has("previouslyPlaced")) {
            obj.get("previouslyPlaced") as? Boolean ?: error("Yerleşme bilgisi geçersiz.")
        } else null
        val obp = nullableObp(obj)
        val targetNetTyt = nullableFloat(obj, "target_net_tyt")
        val targetNetAyt = nullableFloat(obj, "target_net_ayt")
        val examDateMillis = if (obj.isNull("exam_date_millis")) null else obj.optLong("exam_date_millis")
        val dailyGoal = if (obj.isNull("daily_goal")) null else obj.optInt("daily_goal")
        val dailyStudyGoalHours = if (obj.has("daily_study_goal_hours") && !obj.isNull("daily_study_goal_hours")) obj.optInt("daily_study_goal_hours").takeIf { it in 1..16 } else null
        val learningFieldRaw = obj.optString("learning_field", "SAYISAL")
        val learningField = AytField.valueOf(learningFieldRaw.takeIf { it.isNotEmpty() } ?: "SAYISAL")
        val aiBaseUrlRaw = obj.optString("ai_base_url", "")
        val aiBaseUrl = aiBaseUrlRaw.takeIf { it.isNotEmpty() }
        val aiModelRaw = obj.optString("ai_model", "")
        val aiModel = aiModelRaw.takeIf { it.isNotEmpty() }

        previouslyPlaced?.let { AppSettings.setPreviouslyPlaced(context, it) }
        if (obj.has("obp")) AppSettings.setObp(context, obp)
        if (obj.has("target_net_tyt")) AppSettings.setTargetNet(context, ExamType.TYT, targetNetTyt)
        if (obj.has("target_net_ayt")) AppSettings.setTargetNet(context, ExamType.AYT, targetNetAyt)
        if (obj.has("exam_date_millis")) AppSettings.setExamDateMillis(context, examDateMillis)
        if (obj.has("daily_goal")) AppSettings.setDailyGoal(context, dailyGoal)
        dailyStudyGoalHours?.let { AppSettings.setDailyStudyGoalHours(context, it) }
        if (obj.has("learning_field")) AppSettings.setLearningField(context, learningField)
        aiBaseUrl?.let { AppSettings.setAiBaseUrl(context, it) }
        aiModel?.let { AppSettings.setAiModel(context, it) }

        return Parsed(obp, targetNetTyt, targetNetAyt, examDateMillis, dailyGoal,
            dailyStudyGoalHours, learningField, aiBaseUrl, aiModel)
    }

    private fun nullableObp(obj: JSONObject): Float? {
        if (!obj.has("obp") || obj.isNull("obp")) return null
        val raw = obj.opt("obp")
        val value = when (raw) {
            is Number -> raw.toFloat()
            is String -> raw.trim().takeIf { it.isNotEmpty() }?.toFloatOrNull()
                ?: throw IllegalArgumentException("Yedekteki OBP sayısal değil.")
            else -> throw IllegalArgumentException("Yedekteki OBP sayısal değil.")
        }
        require(value.isFinite() && value in 0f..100f) {
            "Yedekteki OBP 0–100 aralığında olmalı."
        }
        return value
    }

    private fun nullableFloat(obj: JSONObject, key: String): Float? {
        return if (obj.isNull(key) || obj.optString(key).isEmpty()) null
            else obj.optDouble(key).toFloat()
    }
}
