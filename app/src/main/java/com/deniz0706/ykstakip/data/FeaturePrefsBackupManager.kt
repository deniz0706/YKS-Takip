package com.deniz0706.ykstakip.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backups the small offline feature stores that are not part of Room or the
 * older dedicated settings exporters. Only an explicit allow-list is included;
 * API keys and credentials are never read by this class.
 */
internal object FeaturePrefsBackupManager {
    val PREFERENCE_FILES = listOf(
        "review_xp_ledger",
        "yks_study_resources",
        "yks_daily_checkins",
        "yks_pomodoro_breaks",
        "yks_streak_freezes",
        "yks_productivity_sessions",
        "yks_backup_targets",
        "yks_level_celebration"
    )

    fun exportJson(context: Context): String {
        val root = JSONObject()
        PREFERENCE_FILES.forEach { name ->
            val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val values = JSONObject()
            preferences.all.forEach valueLoop@{ (key, value) ->
                if (key.contains("secret", true) || key.contains("token", true) ||
                    key.contains("password", true) || key.contains("api_key", true)
                ) return@valueLoop
                val encoded = encode(value) ?: return@valueLoop
                values.put(key, encoded)
            }
            root.put(name, values)
        }
        return root.toString()
    }

    fun importJson(context: Context, json: String) {
        val root = JSONObject(json)
        PREFERENCE_FILES.forEach { name ->
            val values = root.optJSONObject(name) ?: return@forEach
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            values.keys().forEach keyLoop@{ key ->
                val encoded = values.optJSONObject(key) ?: return@keyLoop
                when (encoded.optString("type")) {
                    "string" -> editor.putString(key, encoded.optString("value"))
                    "boolean" -> editor.putBoolean(key, encoded.optBoolean("value"))
                    "int" -> editor.putInt(key, encoded.optInt("value"))
                    "long" -> editor.putLong(key, encoded.optLong("value"))
                    "float" -> editor.putFloat(key, encoded.optDouble("value").toFloat())
                    "string_set" -> {
                        val array = encoded.optJSONArray("value") ?: JSONArray()
                        editor.putStringSet(key, (0 until array.length()).mapNotNull { array.optString(it) }.toSet())
                    }
                }
            }
            check(editor.commit()) { "Yerel özellik verileri kaydedilemedi: $name" }
        }
    }

    private fun encode(value: Any?): JSONObject? = when (value) {
        is String -> JSONObject().put("type", "string").put("value", value)
        is Boolean -> JSONObject().put("type", "boolean").put("value", value)
        is Int -> JSONObject().put("type", "int").put("value", value)
        is Long -> JSONObject().put("type", "long").put("value", value)
        is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
        is Set<*> -> JSONObject().put("type", "string_set").put("value",
            JSONArray(value.filterIsInstance<String>()))
        else -> null
    }
}
