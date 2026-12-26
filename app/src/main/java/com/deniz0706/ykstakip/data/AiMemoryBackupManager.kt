package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persists and restores consented AI coach memory so it survives backup/restore.
 * Only explicitly user-consented memories are exported; never auto-captured data. */
object AiMemoryBackupManager {
    const val SCHEMA = "yks_takip_ai_memory_backup"

    data class Parsed(
        val memories: List<MemoryData>
    ) {
        data class MemoryData(
            val id: String,
            val category: String,
            val content: String,
            val createdAt: Long,
            val updatedAt: Long,
            val source: String
        )
    }

    /** Exports consented AI memories from SharedPreferences to JSON. */
    fun exportJson(context: Context): String {
        val repository = AiMemoryRepository(context)
        val memories = repository.all()
        check(!repository.hasUnreadableLegacyData()) {
            "AI hafızası okunamadı. Veri kaybını önlemek için yedek oluşturma durduruldu."
        }
        val exported = JSONArray()
        memories.filterNot {
            it.source == "auto_capture" || it.source == "explicit_self_description"
        }.forEach { memory ->
            exported.put(JSONObject().apply {
                put("id", memory.id)
                put("category", memory.category)
                put("content", memory.content)
                put("createdAt", memory.createdAt)
                put("updatedAt", memory.updatedAt)
                put("source", memory.source)
            })
        }
        return JSONObject().apply {
            put("schema", SCHEMA)
            put("version", 1)
            put("memories", exported)
        }.toString(2)
    }

    /** Imports consented AI memories from JSON into SharedPreferences, merging with existing. */
    fun importJson(context: Context, raw: String): Parsed {
        val obj = JSONObject(raw)
        require(obj.has("schema") && obj.get("schema") == SCHEMA) { "Bu AI hafıza yedeği değil." }
        val version = obj.get("version")
        require(version is Number && version.toDouble() == 1.0) {
            "Bilinmeyen AI hafıza yedek sürümü."
        }
        val incoming = obj.get("memories") as? JSONArray
            ?: error("AI hafıza yedeği kayıt listesi içermiyor.")
        val validated = mutableListOf<AiMemoryRepository.Memory>()
        for (i in 0 until incoming.length()) {
            val item = incoming.getJSONObject(i)
            fun stringValue(key: String, default: String? = null): String {
                if (!item.has(key)) return requireNotNull(default) { "Eksik AI hafıza yedek alanı: $key" }
                return item.get(key) as? String ?: error("Geçersiz AI hafıza yedek alanı: $key")
            }
            fun longValue(key: String): Long {
                if (!item.has(key)) return 0L
                val value = item.get(key)
                require(value is Number && value.toDouble().isFinite() &&
                    value.toDouble() % 1.0 == 0.0 && value.toDouble() >= 0.0 &&
                    value.toDouble() <= Long.MAX_VALUE.toDouble()) {
                    "Geçersiz AI hafıza yedek alanı: $key"
                }
                return value.toLong()
            }
            val id = stringValue("id")
            val category = stringValue("category", "Not")
            val content = stringValue("content").trim()
            val source = stringValue("source", "restored").ifBlank { "restored" }
            require(id.isNotBlank() && content.isNotBlank()) { "Boş AI hafıza yedek kaydı." }
            if (source == "auto_capture" || source == "explicit_self_description") continue
            validated.add(AiMemoryRepository.Memory(
                id = id,
                category = category,
                content = content,
                createdAt = longValue("createdAt"),
                updatedAt = longValue("updatedAt"),
                source = source
            ))
        }

        val added = AiMemoryRepository(context).mergeRestoredMemories(validated)
        return Parsed(added.map { memory ->
            Parsed.MemoryData(
                id = memory.id,
                category = memory.category,
                content = memory.content,
                createdAt = memory.createdAt,
                updatedAt = memory.updatedAt,
                source = memory.source
            )
        })
    }
}
