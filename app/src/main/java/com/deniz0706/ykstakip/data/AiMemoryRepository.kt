package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/**
 * Long-term, on-device memory for the AI coach.
 *
 * Legacy records stay readable. New records require an explicit save action.
 */
class AiMemoryRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("AI hafızası")

    data class Memory(
        val id: String,
        val category: String,
        val content: String,
        val createdAt: Long,
        val updatedAt: Long,
        val source: String
    )

    fun all(): List<Memory> = readAll().sortedByDescending { it.updatedAt }

    fun hasUnreadableLegacyData(): Boolean = writeGuard.isBlocked

    /** Merge already validated, explicitly consented memories without bypassing the store guard. */
    fun mergeRestoredMemories(incoming: List<Memory>): List<Memory> = synchronized(memoryLock) {
        val current = readAll().toMutableList()
        writeGuard.requireWritable()
        val existingIds = current.mapTo(mutableSetOf()) { it.id }
        val added = incoming.filter { memory ->
            memory.id.isNotBlank() && memory.content.isNotBlank() &&
                memory.source != "auto_capture" &&
                memory.source != "explicit_self_description" &&
                existingIds.add(memory.id)
        }
        if (added.isNotEmpty()) persist(current + added)
        return added
    }

    fun remember(content: String, source: String = "user_explicit"): Memory? = synchronized(memoryLock) {
        val clean = content.trim().replace(Regex("\\s+"), " ")
        require(clean.length in 2..MAX_CONTENT_LENGTH) { "Hafıza kaydı 2–500 karakter olmalı." }
        val now = System.currentTimeMillis()
        val current = readAll().toMutableList()
        val normalized = normalize(clean)
        val index = current.indexOfFirst { normalize(it.content) == normalized }
        val previous = current.getOrNull(index)
        val memory = Memory(
            id = previous?.id ?: UUID.randomUUID().toString(),
            category = categorize(clean),
            content = clean.take(MAX_CONTENT_LENGTH),
            createdAt = previous?.createdAt ?: now,
            updatedAt = now,
            source = source
        )
        if (index >= 0) current[index] = memory else current.add(memory)
        persist(current.sortedByDescending { it.updatedAt })
        return memory
    }

    /** Return conservative candidates; partial matches are never deleted automatically. */
    fun findMatching(query: String): List<Memory> {
        val needle = normalize(query)
        if (needle.length < MIN_DELETE_QUERY_LENGTH) return emptyList()
        return all().filter { normalize(it.content).contains(needle) }
    }

    /** Delete only an exact full-record match, never a broad substring match. */
    fun forgetMatching(query: String): Int = synchronized(memoryLock) {
        val needle = normalize(query)
        if (needle.length < MIN_DELETE_QUERY_LENGTH) return 0
        val current = readAll()
        val remaining = current.filterNot { normalize(it.content) == needle }
        val removed = current.size - remaining.size
        if (removed > 0) persist(remaining)
        return removed
    }
    /** A compact, stable snapshot for the model; most recently updated memories come first. */
    fun promptSnapshot(maxItems: Int = 24, maxChars: Int = 2400): String {
        val selected = all().filter { it.source == "user_explicit" }.take(maxItems)
        if (selected.isEmpty()) return ""
        val output = StringBuilder()
        selected.forEach { memory ->
            val line = "- [${memory.category}] ${memory.content}\n"
            if (output.length + line.length > maxChars) return@forEach
            output.append(line)
        }
        return output.toString().trim()
    }

    private fun legacyId(index: Int, item: JSONObject): String =
        UUID.nameUUIDFromBytes("legacy:$index:$item".toByteArray()).toString()

    private fun readAll(): List<Memory> {
        val raw = prefs.getString(KEY_MEMORIES, null) ?: run {
            writeGuard.markReadable()
            return emptyList()
        }
        val loaded = try {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                fun stringValue(key: String, default: String? = null): String {
                    if (!item.has(key)) return requireNotNull(default) { "Eksik AI hafıza alanı: $key" }
                    return item.get(key) as? String ?: error("Geçersiz AI hafıza alanı: $key")
                }
                fun longValue(key: String): Long {
                    if (!item.has(key)) return 0L
                    val value = item.get(key)
                    require(value is Number && value.toDouble().isFinite() &&
                        value.toDouble() % 1.0 == 0.0 &&
                        value.toDouble() >= 0.0 &&
                        value.toDouble() <= Long.MAX_VALUE.toDouble()) {
                        "Geçersiz AI hafıza alanı: $key"
                    }
                    return value.toLong()
                }
                // Older stores allowed a missing/blank ID and assigned one in memory.
                // Keep that legacy behavior while still rejecting malformed record content.
                val id = if (!item.has("id") || item.isNull("id")) {
                    legacyId(index, item)
                } else {
                    stringValue("id").ifBlank { legacyId(index, item) }
                }
                val content = stringValue("content").trim()
                require(content.isNotBlank()) { "Boş AI hafıza kaydı." }
                Memory(
                    id = id,
                    category = stringValue("category", "Not"),
                    content = content,
                    createdAt = longValue("createdAt"),
                    updatedAt = longValue("updatedAt"),
                    source = stringValue("source", "legacy")
                )
            }.also { writeGuard.markReadable() }
        } catch (_: Exception) {
            writeGuard.markUnreadable()
            emptyList()
        }
        return loaded
    }

    private fun persist(memories: List<Memory>) {
        writeGuard.requireWritable()
        val array = JSONArray()
        memories.forEach { memory ->
            array.put(JSONObject().apply {
                put("id", memory.id)
                put("category", memory.category)
                put("content", memory.content)
                put("createdAt", memory.createdAt)
                put("updatedAt", memory.updatedAt)
                put("source", memory.source)
            })
        }
        check(prefs.edit().putString(KEY_MEMORIES, array.toString()).commit()) {
            "AI hafızası kaydedilemedi."
        }
    }

    private fun categorize(value: String): String {
        val text = value.lowercase(Locale.forLanguageTag("tr-TR"))
        return when {
            listOf("adım ", "benim adım", "ismim", "adı ").any(text::contains) -> "İsim"
            listOf("hocam", "öğretmenim", "öğretmeni", "arkadaşım", "annem", "babam").any(text::contains) -> "Kişi"
            listOf("tercih", "seviyorum", "sevmiyorum", "istemiyorum", "bundan sonra", "şöyle anlat").any(text::contains) -> "Tercih"
            listOf("hedefim", "hedefi:", "hedef olarak", "istiyorum", "amacım").any(text::contains) -> "Hedef"
            listOf("kaynak", "kitap", "deneme", "yayın").any(text::contains) -> "Kaynak"
            listOf("konusunda", "konuyu", "dersinde", "matematik", "fizik", "kimya", "biyoloji", "türkçe").any(text::contains) -> "Akademik"
            else -> "Not"
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.forLanguageTag("tr-TR")), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /** Delete only records the user actually reviewed, including for bulk removal. */
    fun removeReviewed(records: List<Memory>) = synchronized(memoryLock) {
        val current = readAll()
        writeGuard.requireWritable()
        val selected = records.toSet()
        check(selected.isNotEmpty() && current.containsAll(selected)) { "Hafıza değişti. Yeniden açın." }
        persist(current.filterNot { it in selected })
    }

    companion object {
        private val memoryLock = Any()
        private const val PREFS = "ai_coach_long_term_memory"
        private const val KEY_MEMORIES = "memories_v1"
        private const val MAX_CONTENT_LENGTH = 500
        private const val MIN_DELETE_QUERY_LENGTH = 4
    }
}
