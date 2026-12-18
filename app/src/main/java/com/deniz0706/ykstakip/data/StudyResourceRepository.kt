package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Offline book/source progress. User-facing progress is based on completed pages. */
data class StudyResource(
    val id: Long,
    val title: String,
    val totalPages: Int,
    val completedPages: Int,
    val totalTests: Int,
    val completedTests: Int
) {
    val pageProgress: Float
        get() = if (totalPages <= 0) 0f
            else (completedPages.coerceIn(0, totalPages).toFloat() / totalPages).coerceIn(0f, 1f)

    val testProgress: Float
        get() = if (totalTests <= 0) 0f
            else (completedTests.coerceIn(0, totalTests).toFloat() / totalTests).coerceIn(0f, 1f)

    /** Test counters remain readable for old backup compatibility, but do not affect progress. */
    val progress: Float
        get() = pageProgress
}

class StudyResourceRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_study_resources", Context.MODE_PRIVATE)
    private val writeGuard = LegacyDataWriteGuard("Kaynak ilerlemesi")

    fun getAll(): List<StudyResource> = try {
        val array = JSONArray(prefs.getString(KEY_ITEMS, "[]"))
        val resources = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            fun intValue(key: String, default: Int? = null): Int {
                if (!item.has(key)) return requireNotNull(default) { "Eksik alan: $key" }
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
                "Geçersiz kaynak kimliği."
            }
            val titleValue = item.get("title")
            require(titleValue is String && titleValue.isNotBlank()) {
                "Geçersiz kaynak başlığı."
            }
            val pages = intValue("totalPages")
            val completedPages = intValue("completedPages")
            val tests = intValue("totalTests", 0)
            val completedTests = intValue("completedTests", 0)
            require(pages >= 0 && completedPages in 0..pages &&
                tests >= 0 && completedTests in 0..tests) {
                "Geçersiz kaynak ilerlemesi."
            }
            StudyResource(
                id = idValue.toLong(),
                title = titleValue,
                totalPages = pages,
                completedPages = completedPages,
                totalTests = tests,
                completedTests = completedTests
            )
        }
        require(resources.map { it.id }.distinct().size == resources.size) {
            "Tekrarlanan kaynak kimliği."
        }
        resources.sortedBy { it.title.lowercase() }.also { writeGuard.markReadable() }
    } catch (_: Exception) {
        writeGuard.markUnreadable()
        emptyList()
    }

    fun save(resource: StudyResource) {
        require(resource.title.isNotBlank())
        require(resource.totalPages >= 0 && resource.totalTests >= 0)
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.id == resource.id }
        if (index >= 0) current[index] = resource else current.add(resource)
        persist(current)
    }

    fun delete(id: Long) {
        persist(getAll().filterNot { it.id == id })
    }

    private fun persist(items: List<StudyResource>) {
        writeGuard.requireWritable()
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("totalPages", item.totalPages)
                put("completedPages", item.completedPages.coerceIn(0, item.totalPages))
                put("totalTests", item.totalTests)
                put("completedTests", item.completedTests.coerceIn(0, item.totalTests))
            })
        }
        check(prefs.edit().putString(KEY_ITEMS, array.toString()).commit()) {
            "Kaynak ilerlemesi kaydedilemedi."
        }
    }

    companion object { private const val KEY_ITEMS = "items" }
}
