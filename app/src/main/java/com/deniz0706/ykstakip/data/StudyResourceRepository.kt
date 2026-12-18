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
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val pages = item.optInt("totalPages").coerceAtLeast(0)
            val tests = item.optInt("totalTests").coerceAtLeast(0)
            StudyResource(
                id = item.optLong("id"),
                title = item.optString("title"),
                totalPages = pages,
                completedPages = item.optInt("completedPages").coerceIn(0, pages),
                totalTests = tests,
                completedTests = item.optInt("completedTests").coerceIn(0, tests)
            )
        }.filter { it.title.isNotBlank() }.sortedBy { it.title.lowercase() }
            .also { writeGuard.markReadable() }
    } catch (_: Exception) {
        writeGuard.markUnreadable()
        emptyList()
    }

    fun save(resource: StudyResource) {
        writeGuard.requireWritable()
        require(resource.title.isNotBlank())
        require(resource.totalPages >= 0 && resource.totalTests >= 0)
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.id == resource.id }
        if (index >= 0) current[index] = resource else current.add(resource)
        persist(current)
    }

    fun delete(id: Long) {
        writeGuard.requireWritable()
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
