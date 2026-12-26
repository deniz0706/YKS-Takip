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

    private fun sensitive(key: String) = listOf("secret", "token", "password", "api_key")
        .any { key.contains(it, ignoreCase = true) }

    fun exportJson(context: Context): String {
        val root = JSONObject()
        PREFERENCE_FILES.forEach { name ->
            val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val values = JSONObject()
            preferences.all.forEach valueLoop@{ (key, value) ->
                if (sensitive(key)) return@valueLoop
                val encoded = encode(value) ?: return@valueLoop
                values.put(key, encoded)
            }
            root.put(name, values)
        }
        return root.toString()
    }

    fun importJson(context: Context, json: String) {
        val root = JSONObject(json)
        // Validate every file before committing even the first editor.
        val edits = PREFERENCE_FILES.mapNotNull { name ->
            if (!root.has(name)) return@mapNotNull null
            val values = root.getJSONObject(name)
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            values.keys().forEach { key ->
                require(!sensitive(key)) { "Yedekte izin verilmeyen bir alan var." }
                val encoded = values.getJSONObject(key)
                val value = encoded.get("value")
                if (name == "yks_productivity_sessions" && key in setOf("applied_session_ids", "sessions")) {
                    require(encoded.getString("type") == "string")
                }
                when (encoded.getString("type")) {
                    "string" -> {
                        require(value is String)
                        if (name == "yks_productivity_sessions" && key == "applied_session_ids") {
                            val ids = readOperationIds(prefs.getString(key, "[]")!!) + readOperationIds(value)
                            editor.putString(key, JSONArray(ids.toList()).toString())
                        } else editor.putString(key, value)
                    }
                    "boolean" -> editor.putBoolean(key, value as Boolean)
                    "int" -> editor.putInt(key, value as Int)
                    "long" -> {
                        require(value is Int || value is Long)
                        editor.putLong(key, (value as Number).toLong())
                    }
                    "float" -> editor.putFloat(key, (value as Number).toFloat().also { require(it.isFinite()) })
                    "string_set" -> {
                        val array = value as JSONArray
                        editor.putStringSet(key, (0 until array.length()).map { array.get(it) as String }.toSet())
                    }
                    else -> error("Bilinmeyen özellik yedek türü.")
                }
            }
            name to editor
        }
        edits.forEach { (name, editor) ->
            check(editor.commit()) { "Yerel özellik verileri kaydedilemedi: $name" }
        }
    }

    private fun readOperationIds(raw: String): Set<String> {
        val array = JSONArray(raw)
        return (0 until array.length()).map { (array.get(it) as String).also { id -> require(id.isNotBlank()) } }.toSet()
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
