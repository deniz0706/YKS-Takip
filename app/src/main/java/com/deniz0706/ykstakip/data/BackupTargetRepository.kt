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
        require(array.length() <= MAX_TARGETS) { "Yedek hedef sayısı sınırı aşıldı." }
        val targets = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            fun intValue(key: String): Int {
                val value = item.get(key)
                require(value is Number) { "Geçersiz alan: $key" }
                val numeric = value.toDouble()
                require(numeric.isFinite() && numeric % 1.0 == 0.0 &&
                    numeric >= Int.MIN_VALUE && numeric <= Int.MAX_VALUE) {
                    "Geçersiz alan: $key"
                }
                return value.toInt()
            }
            val idValue = item.get("id")
            require(idValue is Number && idValue.toDouble().isFinite() &&
                idValue.toDouble() > 0 && idValue.toDouble() % 1.0 == 0.0) {
                "Geçersiz yedek hedef kimliği."
            }
            val nameValue = item.get("name")
            require(nameValue is String && nameValue.isNotBlank()) {
                "Geçersiz yedek hedef adı."
            }
            val modeValue = if (item.has("mode")) item.get("mode") else "SAY"
            require(modeValue is String) { "Geçersiz hedef türü." }
            val rank = intValue("targetRank")
            val mode = normalizeMode(modeValue)
            require(rank > 0 && mode in SUPPORTED_MODES) { "Geçersiz yedek hedef." }
            BackupTarget(
                id = idValue.toLong(),
                name = nameValue.trim(),
                targetRank = rank,
                mode = mode
            )
        }
        require(targets.map { it.id }.distinct().size == targets.size) {
            "Tekrarlanan yedek hedef kimliği."
        }
        targets.also { writeGuard.markReadable() }
    } catch (_: Exception) {
        writeGuard.markUnreadable()
        emptyList()
    }

    fun save(target: BackupTarget) {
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
