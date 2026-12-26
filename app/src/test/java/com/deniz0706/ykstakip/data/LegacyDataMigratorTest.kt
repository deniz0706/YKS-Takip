package com.deniz0706.ykstakip.data

import android.app.Application
import android.content.Context
import com.deniz0706.ykstakip.data.local.DatabaseHolder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import kotlin.system.measureTimeMillis

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LegacyDataMigratorTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private val appPrefs: android.content.SharedPreferences
        get() = context.getSharedPreferences("yks_takip_prefs", Context.MODE_PRIVATE)

    @Before
    fun clearLegacyStores() {
        appPrefs.edit().clear().commit()
        context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("yks_takip_study_plan", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("yks_learning_journal", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun malformedExamJsonDoesNotMarkMigrationCompleteOrOverwriteSource() {
        val original = "[{broken exam json]"
        appPrefs.edit().putString("exams_json", original).commit()

        assertThrows(IllegalStateException::class.java) {
            runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }
        }

        assertFalse(LegacyDataMigrator.isMigrationComplete(context))
        assertEquals(original, appPrefs.getString("exams_json", null))
    }

    @Test
    fun failedMigrationCanBeRetriedAfterLegacyDataIsRepaired() {
        val examId = System.currentTimeMillis() * 1_000L
        appPrefs.edit().putString("exams_json", "[{broken exam json]").commit()

        assertThrows(IllegalStateException::class.java) {
            runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }
        }
        assertFalse(LegacyDataMigrator.isMigrationComplete(context))

        appPrefs.edit().putString("exams_json", JSONArray().put(examJson(examId)).toString()).commit()
        runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }

        assertTrue(LegacyDataMigrator.isMigrationComplete(context))
        assertNotNull(
            DatabaseHolder.get(context).examQueriesQueries
                .selectExamById(examId).executeAsOneOrNull()
        )
    }

    @Test
    fun largeMigrationCanResumeAfterProcessDeathWithoutDuplicatingRows() {
        val firstId = System.currentTimeMillis() * 10_000L
        val count = 250
        val exams = JSONArray()
        repeat(count) { index -> exams.put(examJson(firstId + index)) }
        appPrefs.edit().putString("exams_json", exams.toString()).commit()

        val elapsedMs = measureTimeMillis {
            runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }
        }
        assertTrue("250 kayıtlık aktarım beklenenden uzun sürdü: ${elapsedMs}ms", elapsedMs < 60_000)

        val queries = DatabaseHolder.get(context).examQueriesQueries
        val migratedCount = (0 until count).count { index ->
            queries.selectExamById(firstId + index).executeAsOneOrNull() != null
        }
        assertEquals(count, migratedCount)

        // Simulate process death after SQL commits but before the completion marker.
        appPrefs.edit().putBoolean("migrated_to_sqldelight_persistent_v2", false).commit()
        runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }

        val resumedCount = (0 until count).count { index ->
            queries.selectExamById(firstId + index).executeAsOneOrNull() != null
        }
        assertEquals(count, resumedCount)
        assertEquals(1, queries.selectSubjectsForExam(firstId).executeAsList().size)
        assertTrue(LegacyDataMigrator.isMigrationComplete(context))
    }

    @Test
    fun studyJsonRemainsOnLegacyStoreUntilItsUiAndBackupMigrateTogether() {
        val original = """[{"date":"2026-11-28","questionCount":"broken","studyMinutes":30}]"""
        val studyPrefs = context.getSharedPreferences("yks_takip_study", Context.MODE_PRIVATE)
        studyPrefs.edit().putString("study_days", original).commit()

        runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }

        assertEquals(original, studyPrefs.getString("study_days", null))
        assertTrue(LegacyDataMigrator.isMigrationComplete(context))
    }

    @Test
    fun migrationRetainsBranchFlagAndTopicsFromQuestionCountFormat() {
        val id = 182015L
        val data = examJson(id).put("isBranchExam", true)
        data.getJSONArray("subjects").getJSONObject(0).apply {
            remove("blank")
            put("questionCount", 40)
            put("weakTopics", JSONArray().put("Paragraf"))
        }
        val raw = JSONArray().put(data).toString()
        appPrefs.edit().putString("exams_json", raw).commit()
        runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }
        val queries = DatabaseHolder.get(context).examQueriesQueries
        assertEquals(1L, queries.selectExamById(id).executeAsOne().is_branch_exam)
        val subject = queries.selectSubjectsForExam(id).executeAsOne()
        assertEquals(8L, subject.blank)
        assertEquals("Paragraf", JSONArray(subject.weak_topics).getString(0))
        assertEquals(raw, appPrefs.getString("exams_json", null))
    }

    @Test
    fun retryCompletesOnlyMatchingPrefixesWithoutReplacingEditedSqlRows() {
        val queries = DatabaseHolder.get(context).examQueriesQueries
        val raw = JSONArray()
        for (id in listOf(4501L, 4502L)) {
            val item = examJson(id)
            item.getJSONArray("subjects").put(examJson(id).getJSONArray("subjects").getJSONObject(0).put("subject", "Matematik"))
            raw.put(item)
            queries.insertExam(id, item.getString("title"), item.getString("date"), "TYT", null, "", "", 0)
            queries.insertExamSubjects(id, "Türkçe", if (id == 4501L) 30L else 29L, 2, 8, 40, "[]")
        }
        appPrefs.edit().putString("exams_json", raw.toString()).commit()
        runBlocking { LegacyDataMigrator.migrateIfNeeded(context) }
        assertEquals(listOf("Türkçe", "Matematik"), queries.selectSubjectsForExam(4501).executeAsList().map { it.subject })
        assertEquals(29L, queries.selectSubjectsForExam(4502).executeAsOne().correct)
        assertEquals(raw.toString(), appPrefs.getString("exams_json", null))
    }

    private fun examJson(id: Long): JSONObject =
        JSONObject()
            .put("id", id)
            .put("title", "Eski deneme $id")
            .put("date", "2026-12-18")
            .put("type", "TYT")
            .put(
                "subjects",
                JSONArray().put(
                    JSONObject()
                        .put("subject", "Türkçe")
                        .put("correct", 30)
                        .put("wrong", 2)
                        .put("blank", 8)
                        .put("timeMinutes", 40)
                )
            )
}
