package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.deniz0706.ykstakip.domain.model.StudyPlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class StudyPlanBackupManagerTest {

    private lateinit var context: Context
    private val prefs by lazy {
        context.getSharedPreferences("yks_takip_study_plan", Context.MODE_PRIVATE)
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        // Clear plan prefs before each test
        prefs.edit().clear().commit()
    }

    private fun saveItem(item: StudyPlanItem) {
        StudyPlanRepository(context).save(item)
    }

    private fun sampleItem(id: Long, subject: String = "Matematik") = StudyPlanItem(
        id = id,
        dayOfWeek = 1,
        startTime = "08:00",
        endTime = "10:00",
        subject = subject,
        topic = "Fonksiyonlar"
    )

    @Test fun exportsAllPlanItems() {
        val currentWeek = java.time.LocalDate.now()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toString()
        saveItem(StudyPlanItem(id = 1, dayOfWeek = 1, startTime = "08:00", endTime = "10:00", subject = "Matematik", topic = "Fonksiyonlar", completed = true, completedWeek = currentWeek))
        saveItem(StudyPlanItem(id = 2, dayOfWeek = 2, startTime = "14:00", endTime = "16:00", subject = "Fizik", topic = "Mekanik"))

        val json = StudyPlanBackupManager.exportJson(context)
        val parsed = StudyPlanBackupManager.importJson(context, json)

        assertEquals(2, parsed.items.size)
        assertEquals(1L, parsed.items[0].id)
        assertEquals("Matematik", parsed.items[0].subject)
        assertTrue(parsed.items[0].completed)
        assertEquals(currentWeek, parsed.items[0].completedWeek)
        assertEquals(2L, parsed.items[1].id)
        assertEquals("Fizik", parsed.items[1].subject)
        assertFalse(parsed.items[1].completed)
        assertNull(parsed.items[1].completedWeek)
    }

    @Test fun mergeKeepsExistingItemsAddsNewOnes() {
        val currentWeek = java.time.LocalDate.now()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toString()
        saveItem(StudyPlanItem(id = 5, dayOfWeek = 3, startTime = "09:00", endTime = "11:00", subject = "Kimya", topic = "Organik", completed = true, completedWeek = currentWeek))

        val json = """{"schema":"yks_takip_study_plan_backup","version":1,"items":[
            {"id":5,"dayOfWeek":3,"startTime":"10:00","endTime":"12:00","subject":"Kimya","topic":"Anorganik","completed":false,"completedWeek":""},
            {"id":6,"dayOfWeek":4,"startTime":"08:00","endTime":"10:00","subject":"Biyoloji","topic":"Hücre","completed":true,"completedWeek":"$currentWeek"}
        ]}"""
        val parsed = StudyPlanBackupManager.importJson(context, json)

        val existing = StudyPlanRepository(context).getForDay(3).single { it.id == 5L }
        assertEquals("Organik", existing.topic)
        val added = StudyPlanRepository(context).getForDay(4).single { it.id == 6L }
        assertEquals("Biyoloji", added.subject)
        assertTrue(added.completed)
        assertEquals(2, parsed.items.size)
    }

    @Test fun missingSchemaIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            StudyPlanBackupManager.importJson(context, """{"version":1,"items":[]}""")
        }
    }

    @Test fun unknownVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            StudyPlanBackupManager.importJson(context,
                """{"schema":"yks_takip_study_plan_backup","version":99,"items":[]}""")
        }
    }

    @Test fun emptyPlanExportsAndImportsCorrectly() {
        val json = StudyPlanBackupManager.exportJson(context)
        val parsed = StudyPlanBackupManager.importJson(context, json)
        assertTrue(parsed.items.isEmpty())
    }

    @Test fun corruptLocalJsonRefusesExportAndPreservesOriginal() {
        val corrupt = """[{"id":"""
        prefs.edit().putString("study_plan_items", corrupt).commit()

        assertThrows(StudyPlanBackupManager.UnreadableStudyPlan::class.java) {
            StudyPlanBackupManager.exportJson(context)
        }
        assertEquals(corrupt, prefs.getString("study_plan_items", null))
    }

    @Test fun corruptLocalJsonRefusesImportWithoutReplacingOriginal() {
        val corrupt = """not-valid-json"""
        prefs.edit().putString("study_plan_items", corrupt).commit()
        val backup = """{"schema":"yks_takip_study_plan_backup","version":1,"items":[
            {"id":77,"dayOfWeek":1,"startTime":"08:00","endTime":"09:00","subject":"Fizik"}
        ]}"""

        assertThrows(IllegalStateException::class.java) {
            StudyPlanBackupManager.importJson(context, backup)
        }
        assertEquals(corrupt, prefs.getString("study_plan_items", null))
    }

    @Test fun repairedValidJsonReenablesWritesOnSameRepository() {
        val repository = StudyPlanRepository(context)
        prefs.edit().putString("study_plan_items", """[{"id":""").commit()
        assertTrue(repository.getAll().isEmpty())
        assertTrue(repository.hasUnreadableLegacyData())

        prefs.edit().putString(
            "study_plan_items",
            """[{"id":1,"dayOfWeek":1,"startTime":"08:00","endTime":"09:00","subject":"Matematik","topic":"","completed":false,"completedWeek":""}]"""
        ).commit()

        assertEquals(1, repository.getAll().size)
        assertFalse(repository.hasUnreadableLegacyData())
        repository.save(sampleItem(2, "Fizik"))
        assertEquals(2, StudyPlanRepository(context).getAll().size)
    }

    @Test fun absentStoreCanBeWritten() {
        val repository = StudyPlanRepository(context)
        assertTrue(repository.getAll().isEmpty())
        assertFalse(repository.hasUnreadableLegacyData())
        repository.save(sampleItem(3))
        assertEquals(1, StudyPlanRepository(context).getAll().size)
    }
}
