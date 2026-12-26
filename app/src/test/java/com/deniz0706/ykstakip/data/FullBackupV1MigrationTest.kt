package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.data.repository.SqlExamRepository
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.SubjectResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.ExamType
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FullBackupV1MigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
    }

    /** Build a real full-backup ZIP, including the nested learning archive. */
    private fun createFullBackupFixture(version: Int): File {
        val archive = File(context.cacheDir, "full-backup-v$version-${System.nanoTime()}.zip")
        val learning = File(context.cacheDir, "learning-v$version-${System.nanoTime()}.zip")
        try {
            ZipOutputStream(learning.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("learning.json"))
                zip.write(
                    """{"format":"yks-learning-archive","version":1,"outcomes":[],"questions":[]}"""
                        .toByteArray(Charsets.UTF_8)
                )
                zip.closeEntry()
            }

            val manifest = JSONObject().apply {
                put("schema", "yks_takip_full_backup")
                put("version", version)
                put("examCount", 0)
                put("studyDayCount", 0)
                put("learningOutcomeCount", 0)
                put("learningQuestionCount", 0)
                put("photoCount", 0)
            }.toString()

            ZipOutputStream(archive.outputStream()).use { zip ->
                fun entry(name: String, value: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(value.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                entry("manifest.json", manifest)
                entry("exams.json", BackupManager.exportToJson(emptyList()))
                entry("study.json", StudyBackupManager.exportJson(emptyList()))
                if (version >= 2) {
                    // V2 introduced these optional sections. V3 later adds feature_data.json.
                    entry("settings.json", "{}")
                    entry("study_plan.json", "{}")
                    entry("theme.json", "{}")
                    entry("focus_session.json", "{}")
                    entry("exam_session.json", "{}")
                    entry("ai_memory.json", "{}")
                }
                zip.putNextEntry(ZipEntry("learning.zip"))
                learning.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            return archive
        } catch (error: Exception) {
            archive.delete()
            throw error
        } finally {
            learning.delete()
        }
    }

    @Test
    fun realV1ZipIsPreparedAndMarkedAsMigrated() {
        val archive = createFullBackupFixture(1)
        var prepared: FullBackupManager.PreparedImport? = null
        try {
            prepared = FullBackupManager.prepareImport(context, Uri.fromFile(archive))
            assertTrue(prepared.migratedFromV1)
            assertNull(prepared.settingsJson)
            assertNull(prepared.studyPlanJson)
            assertNull(prepared.themeJson)
            assertNull(prepared.focusSessionJson)
            assertNull(prepared.examSessionJson)
            assertNull(prepared.aiMemoryJson)
            assertNull(prepared.featureDataJson)
            assertEquals(0, prepared.examCount)
            assertEquals(0, prepared.studyDayCount)
        } finally {
            prepared?.discard()
            archive.delete()
        }
    }

    @Test
    fun realV2ZipIsPreparedWithItsOptionalSections() {
        val archive = createFullBackupFixture(2)
        var prepared: FullBackupManager.PreparedImport? = null
        try {
            prepared = FullBackupManager.prepareImport(context, Uri.fromFile(archive))
            assertFalse(prepared.migratedFromV1)
            assertTrue(prepared.settingsJson != null)
            assertTrue(prepared.studyPlanJson != null)
            assertTrue(prepared.themeJson != null)
            assertTrue(prepared.focusSessionJson != null)
            assertTrue(prepared.examSessionJson != null)
            assertTrue(prepared.aiMemoryJson != null)
            assertNull(prepared.featureDataJson)
        } finally {
            prepared?.discard()
            archive.delete()
        }
    }

    @Test
    fun unsupportedFullBackupVersionsAreRejectedFromRealZipFiles() {
        listOf(0, 4).forEach { version ->
            val archive = createFullBackupFixture(version)
            try {
                var rejected = false
                try {
                    FullBackupManager.prepareImport(context, Uri.fromFile(archive))
                } catch (_: java.io.IOException) {
                    rejected = true
                }
                assertTrue("Unsupported backup version $version must be rejected", rejected)
            } finally {
                archive.delete()
            }
        }
    }

    @Test fun featurePreferencesRoundTripThroughTheAllowListedBackupSection() {
        val prefs = context.getSharedPreferences("review_xp_ledger", Context.MODE_PRIVATE)
        prefs.edit().clear().putInt("2026-11-30", 42).putString("ledger_version", "1").commit()
        val json = FeaturePrefsBackupManager.exportJson(context)
        prefs.edit().clear().commit()

        FeaturePrefsBackupManager.importJson(context, json)

        assertEquals(42, prefs.getInt("2026-11-30", 0))
        assertEquals("1", prefs.getString("ledger_version", null))
    }

    @Test fun prepareImportDoesNotApplySettingsBeforeWholeArchiveIsValidated() {
        AppSettings.setObp(context, 87.5f)
        AppSettings.setDailyGoal(context, 47)
        AppSettings.setTargetNet(context, ExamType.TYT, 101.5f)
        AppSettings.setLearningField(context, AytField.ESIT_AGIRLIK)
        val archive = File(context.cacheDir, "invalid-full-backup-" + System.nanoTime() + ".zip")
        val manifest = JSONObject().apply {
            put("schema", "yks_takip_full_backup")
            put("version", 2)
            put("examCount", 0)
            put("studyDayCount", 0)
            put("learningOutcomeCount", 0)
            put("learningQuestionCount", 0)
            put("photoCount", 0)
        }.toString()
        val settings = JSONObject().apply {
            put("schema", SettingsBackupManager.SCHEMA)
            put("version", 1)
            put("obp", 99.9)
            put("daily_goal", 88)
            put("target_net_tyt", 115.0)
            put("learning_field", "SAYISAL")
        }.toString()

        try {
            ZipOutputStream(archive.outputStream()).use { zip ->
                fun entry(name: String, value: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(value.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                entry("manifest.json", manifest)
                entry("exams.json", "[]")
                entry("study.json", StudyBackupManager.exportJson(emptyList()))
                entry("settings.json", settings)
                // A non-empty but invalid nested archive forces validation to fail
                // after all optional sections have been encountered.
                entry("learning.zip", "not-a-valid-zip")
            }

            var failed = false
            try {
                FullBackupManager.prepareImport(context, Uri.fromFile(archive))
            } catch (_: Exception) {
                failed = true
            }
            assertTrue("Invalid learning archive must be rejected", failed)
            assertEquals(87.5f, AppSettings.getObp(context)!!, 0.001f)
            assertEquals(47, AppSettings.getDailyGoal(context))
            assertEquals(101.5f, AppSettings.getTargetNet(context, ExamType.TYT)!!, 0.001f)
            assertEquals(AytField.ESIT_AGIRLIK, AppSettings.getLearningField(context))
        } finally {
            archive.delete()
        }
    }


    @Test fun currentArchiveRoundTripsThroughTheProductionWriterAndRepeatedMerge() {
        val archive = File.createTempFile("current-backup", ".zip", context.cacheDir)
        val uri = Uri.fromFile(archive)
        val day = com.deniz0706.ykstakip.domain.model.StudyDay("2026-05-11", 42, 37)
        val journal = StudyRepository(context)
        val memory = AiMemoryRepository(context)
        AppSettings.setPreviouslyPlaced(context, true)
        val exams = SqlExamRepository.getInstance(context)
        val branch = Exam(
            id = 901L, title = "Fizik", date = day.date, type = ExamType.TYT,
            subjects = listOf(SubjectResult("Fizik", 5, 1, 1, 10, listOf("Aynalar"))),
            isBranchExam = true
        )
        runBlocking { exams.saveExam(branch) }
        journal.save(day)
        memory.remember("Çarşamba tekrar yap")
        AppSettings.setObp(context, 88.2f)
        try {
            FullBackupManager.exportTo(context, uri)
            AppSettings.setPreviouslyPlaced(context, false)
            runBlocking { exams.deleteExam(branch.id) }
            journal.delete(day.date)
            memory.removeReviewed(memory.all())
            AppSettings.setObp(context, null)
            repeat(2) { attempt ->
                val prepared = FullBackupManager.prepareImport(context, uri)
                val result = FullBackupManager.merge(context, prepared)
                assertEquals(if (attempt == 0) 1 else 0, result.studyDaysAdded)
                assertTrue(AppSettings.getPreviouslyPlaced(context))
                assertEquals(branch, runBlocking { exams.getExamById(branch.id).first() })
                assertEquals(day, journal.get(day.date))
                assertEquals(88.2f, AppSettings.getObp(context)!!, 0.001f)
                assertEquals("Çarşamba tekrar yap", memory.all().single().content)
            }
        } finally {
            archive.delete()
        }
    }

    @Test fun restorePreservesLocalReplayIdsAndRejectsInvalidTypesBeforeWrites() {
        val prefs = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)
        val ids = "applied_session_ids"
        prefs.edit().putString(ids, """["incoming"]""").commit()
        val exported = FeaturePrefsBackupManager.exportJson(context)
        prefs.edit().putString(ids, """["local"]""").commit()
        repeat(2) { FeaturePrefsBackupManager.importJson(context, exported) }
        assertEquals("""["local","incoming"]""", prefs.getString(ids, null))

        val ledger = context.getSharedPreferences("review_xp_ledger", Context.MODE_PRIVATE)
        ledger.edit().putInt("xp", 8).commit()
        val invalid = """{"review_xp_ledger":{"xp":{"type":"int","value":0}},
            "yks_productivity_sessions":{"applied_session_ids":{"type":"string","value":"[42]"}}}"""
        assertTrue(runCatching { FeaturePrefsBackupManager.importJson(context, invalid) }.isFailure)
        assertEquals(8, ledger.getInt("xp", 0))
        assertEquals("""["local","incoming"]""", prefs.getString(ids, null))
    }
}
