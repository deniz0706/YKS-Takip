package com.deniz0706.ykstakip.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Offline book/source progress. Each resource tracks page and test completion independently. */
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

    /** Each tracked dimension has equal weight; pages no longer drown out test completion. */
    val progress: Float
        get() {
            val dimensions = buildList {
                if (totalPages > 0) add(pageProgress)
                if (totalTests > 0) add(testProgress)
            }
            return dimensions.takeIf { it.isNotEmpty() }?.average()?.toFloat()?.coerceIn(0f, 1f) ?: 0f
        }
}

class StudyResourceRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_study_resources", Context.MODE_PRIVATE)

    fun getAll(): List<StudyResource> = runCatching {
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
    }.getOrDefault(emptyList())

    fun save(resource: StudyResource) {
        require(resource.title.isNotBlank())
        require(resource.totalPages >= 0 && resource.totalTests >= 0)
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { it.id == resource.id }
        if (index >= 0) current[index] = resource else current.add(resource)
        persist(current)
    }

    fun delete(id: Long) = persist(getAll().filterNot { it.id == id })

    private fun persist(items: List<StudyResource>) {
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
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    companion object { private const val KEY_ITEMS = "items" }
}
