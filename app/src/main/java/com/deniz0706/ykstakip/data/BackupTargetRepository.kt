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

/** The primary YÖK Atlas target is stored separately for each score type. */
data class SavedRankingTarget(
    val name: String,
    val targetRank: Int?,
    val mode: String
)

class BackupTargetRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_backup_targets", Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("Yedek hedefler")

    fun getAll(): List<BackupTarget> = try {
        val array = JSONArray(prefs.getString(KEY_TARGETS, "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            BackupTarget(
                id = item.optLong("id"),
                name = item.optString("name").trim(),
                targetRank = item.optInt("targetRank"),
                mode = normalizeMode(item.optString("mode", "SAY"))
            )
        }.filter { it.name.isNotBlank() && it.targetRank > 0 && it.mode in SUPPORTED_MODES }
            .take(MAX_TARGETS)
            .also { writeGuard.markReadable() }
    } catch (_: Exception) {
        writeGuard.markUnreadable()
        emptyList()
    }

    fun save(target: BackupTarget) {
        writeGuard.requireWritable()
        require(target.name.isNotBlank())
        require(target.targetRank > 0)
        require(normalizeMode(target.mode) in SUPPORTED_MODES)
        val normalized = target.copy(mode = normalizeMode(target.mode))
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.id == normalized.id }
        if (index >= 0) current[index] = normalized
        else {
            require(current.size < MAX_TARGETS) { "En fazla üç yedek hedef ekleyebilirsin." }
            current.add(normalized)
        }
        writeTargets(current)
    }

    fun delete(id: Long) {
        writeGuard.requireWritable()
        writeTargets(getAll().filterNot { it.id == id })
    }

    fun selectedMode(): String = normalizeMode(prefs.getString(KEY_SELECTED_MODE, "SAY").orEmpty())
        .takeIf { it in SUPPORTED_MODES } ?: "SAY"

    fun setSelectedMode(mode: String) {
        val normalized = normalizeMode(mode)
        require(normalized in SUPPORTED_MODES)
        prefs.edit().putString(KEY_SELECTED_MODE, normalized).apply()
    }

    fun primaryTarget(mode: String): SavedRankingTarget? {
        val normalized = normalizeMode(mode)
        if (normalized !in SUPPORTED_MODES) return null
        val name = prefs.getString(primaryKey(normalized, "name"), null)?.trim().orEmpty()
        if (name.isBlank()) return null
        return SavedRankingTarget(
            name = name,
            targetRank = prefs.getString(primaryKey(normalized, "rank"), null)?.toIntOrNull()?.takeIf { it > 0 },
            mode = normalized
        )
    }

    fun savePrimaryTarget(target: SavedRankingTarget) {
        val mode = normalizeMode(target.mode)
        require(mode in SUPPORTED_MODES)
        require(target.name.isNotBlank())
        val edit = prefs.edit()
            .putString(primaryKey(mode, "name"), target.name.trim())
            .putString(primaryKey(mode, "rank"), target.targetRank?.takeIf { it > 0 }?.toString().orEmpty())
        edit.apply()
    }

    private fun writeTargets(targets: List<BackupTarget>) {
        writeGuard.requireWritable()
        val array = JSONArray()
        targets.take(MAX_TARGETS).forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("targetRank", item.targetRank)
                put("mode", normalizeMode(item.mode))
            })
        }
        check(prefs.edit().putString(KEY_TARGETS, array.toString()).commit()) {
            "Yedek hedefler kaydedilemedi."
        }
    }

    private fun primaryKey(mode: String, field: String) = "primary_${mode}_$field"

    private fun normalizeMode(mode: String): String = when (mode.trim().uppercase(java.util.Locale.ROOT)) {
        "SAY", "SAYISAL" -> "SAY"
        "EA", "ESIT_AGIRLIK" -> "EA"
        "SOZ", "SÖZ", "SOZEL" -> "SÖZ"
        "DIL", "DİL" -> "DİL"
        "TYT" -> "TYT"
        else -> mode.trim().uppercase(java.util.Locale.ROOT)
    }

    companion object {
        private const val KEY_TARGETS = "targets"
        private const val KEY_SELECTED_MODE = "selected_mode"
        val SUPPORTED_MODES = setOf("TYT", "SAY", "EA", "SÖZ", "DİL")
        const val MAX_TARGETS = 3
    }
}
