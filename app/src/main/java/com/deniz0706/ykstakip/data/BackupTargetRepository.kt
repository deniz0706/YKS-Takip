package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Up to three locally saved alternative department/rank targets. */
data class BackupTarget(
    val id: Long,
    val name: String,
    val targetRank: Int,
    val mode: String
)

class BackupTargetRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_backup_targets", Context.MODE_PRIVATE)

    fun getAll(): List<BackupTarget> = runCatching {
        val array = JSONArray(prefs.getString(KEY_TARGETS, "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            BackupTarget(
                id = item.optLong("id"),
                name = item.optString("name").trim(),
                targetRank = item.optInt("targetRank"),
                mode = item.optString("mode", "SAY")
            )
        }.filter { it.name.isNotBlank() && it.targetRank > 0 && it.mode in setOf("TYT", "SAY") }
            .take(MAX_TARGETS)
    }.getOrDefault(emptyList())

    fun save(target: BackupTarget) {
        require(target.name.isNotBlank())
        require(target.targetRank > 0)
        require(target.mode in setOf("TYT", "SAY"))
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.id == target.id }
        if (index >= 0) current[index] = target
        else {
            require(current.size < MAX_TARGETS) { "En fazla üç yedek hedef ekleyebilirsin." }
            current.add(target)
        }
        val array = JSONArray()
        current.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("targetRank", item.targetRank)
                put("mode", item.mode)
            })
        }
        prefs.edit().putString(KEY_TARGETS, array.toString()).apply()
    }

    fun delete(id: Long) {
        val array = JSONArray()
        getAll().filterNot { it.id == id }.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("targetRank", item.targetRank)
                put("mode", item.mode)
            })
        }
        prefs.edit().putString(KEY_TARGETS, array.toString()).apply()
    }

    companion object {
        private const val KEY_TARGETS = "targets"
        const val MAX_TARGETS = 3
    }
}
