package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.flow.first
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FullBackupRestorePreflightTest {
    private lateinit var context: Context
    private lateinit var examPrefs: android.content.SharedPreferences
    private lateinit var focusPrefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        examPrefs = context.getSharedPreferences("yks_exam_session_v1", Context.MODE_PRIVATE)
        focusPrefs = context.getSharedPreferences("yks_focus_session", Context.MODE_PRIVATE)
        examPrefs.edit().clear().commit()
        focusPrefs.edit().clear().commit()
    }

    @Test
    fun pendingExamSaveBlocksRestoreWithoutChangingPreferences() {
        examPrefs.edit().putString("pending_exam_save_v1", "pending-payload").commit()
        val beforeExam = examPrefs.all.toMap()
        val beforeFocus = focusPrefs.all.toMap()

        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        assertEquals(beforeExam, examPrefs.all)
        assertEquals(beforeFocus, focusPrefs.all)
    }

    @Test
    fun everyPendingFocusOperationKeyBlocksRestore() {
        val keys = listOf(
            "save_operation_id",
            "save_operation_date",
            "save_operation_carry_date",
            "save_operation_carry_ms",
            "pending_productivity_segment_id",
            "pending_productivity_started_at",
            "pending_productivity_duration",
            "pending_productivity_questions",
            "segment_id",
            "segment_date",
            "questions_at_start"
        )

        keys.forEach { key ->
            focusPrefs.edit().clear().putString(key, "pending").commit()
            assertThrows("Expected $key to block restore", IOException::class.java) {
                FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
            }
        }
    }

    @Test
    fun positiveStartedAtAndAccumulatedBlockRestore() {
        focusPrefs.edit().clear().putLong("started_at", 1234L).commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        focusPrefs.edit().clear().putLong("accumulated", 1L).commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }
    }

    @Test
    fun malformedTimerNumbersFailClosed() {
        focusPrefs.edit().putString("started_at", "not-a-long").commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }

        focusPrefs.edit().clear().putString("accumulated", "unknown").commit()
        assertThrows(IOException::class.java) {
            FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        }
    }

    @Test
    fun idleConfiguredTimerIsAllowedAndPreferencesRemainUnchanged() {
        focusPrefs.edit()
            .putInt("duration", 45)
            .putBoolean("stopwatch_mode", false)
            .putLong("started_at", 0L)
            .putLong("accumulated", 0L)
            .putLong("carry_ms", 12_000L)
            .commit()
        val before = focusPrefs.all.toMap()

        FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)

        assertEquals(before, focusPrefs.all)
    }

    @Test
    fun emptyDestinationIsAllowed() {
        FullBackupRestorePreflight.ensureNoPendingSessionOperations(context)
        assertTrue(examPrefs.all.isEmpty())
        assertTrue(focusPrefs.all.isEmpty())
    }

    @Test
    fun fullZipMergeRejectsDestinationPendingProductivityOutboxBeforeAnyBusinessWrite() {
        val archive = java.io.File(context.cacheDir, "restore-preflight.zip")
        val learningArchive = java.io.File(context.cacheDir, "restore-learning.zip")
        val productivityPrefs = context.getSharedPreferences("yks_productivity_sessions", Context.MODE_PRIVATE)

        // Build source-side feature data first. These values would overwrite the
        // destination's sessions and applied IDs if merge were allowed to proceed.
        productivityPrefs.edit()
            .putString("sessions", "[{\"id\":\"source-session\"}]")
            .putString("applied_session_ids", "[\"source-session\"]")
            .commit()
        val featureData = FeaturePrefsBackupManager.exportJson(context)
        val focusJson = FocusSessionBackupManager.exportJson(context)
        val examJson = ExamSessionBackupManager.exportJson(context)

        try {
            java.util.zip.ZipOutputStream(learningArchive.outputStream()).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("learning.json"))
                zip.write("""{"format":"yks-learning-archive","version":1,"outcomes":[],"questions":[]}""".toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val manifest = org.json.JSONObject().apply {
                put("schema", "yks_takip_full_backup")
                put("version", 3)
                put("examCount", 0)
                put("studyDayCount", 0)
                put("learningOutcomeCount", 0)
                put("learningQuestionCount", 0)
                put("photoCount", 0)
            }.toString()
            java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
                fun entry(name: String, bytes: ByteArray) {
                    zip.putNextEntry(java.util.zip.ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                fun entry(name: String, value: String) = entry(name, value.toByteArray(Charsets.UTF_8))
                entry("manifest.json", manifest)
                entry("exams.json", "[]")
                entry("study.json", StudyBackupManager.exportJson(emptyList()))
                entry("focus_session.json", focusJson)
                entry("exam_session.json", examJson)
                entry("feature_data.json", featureData)
                entry("learning.zip", learningArchive.readBytes())
            }

            // Prepare the archive while the destination is idle. A pending operation
            // created after preparation must still be caught by merge()'s second guard.
            val prepared = FullBackupManager.prepareImport(context, android.net.Uri.fromFile(archive))

            // Destination-side values differ from the archive and include an outbox.
            productivityPrefs.edit()
                .putString("sessions", "[{\"id\":\"destination-session\"}]")
                .putString("applied_session_ids", "[\"destination-session\"]")
                .commit()
            focusPrefs.edit()
                .putString("pending_productivity_segment_id", "destination-pending-id")
                .putLong("pending_productivity_started_at", 1234L)
                .putLong("pending_productivity_duration", 60_000L)
                .putInt("pending_productivity_questions", 7)
                .commit()

            val preferenceNames = (
                listOf(
                    "yks_takip_prefs", "yks_takip_study", "yks_takip_study_plan",
                    "yks_focus_session", "yks_exam_session_v1",
                    "ai_coach_long_term_memory", "yks_learning_journal"
                ) + FeaturePrefsBackupManager.PREFERENCE_FILES
            ).distinct()
            val preferencesBefore = preferenceNames.associateWith { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()
            }
            val studyDaysBefore = StudyRepository(context).getAll()
            val examsBefore = kotlinx.coroutines.runBlocking {
                com.deniz0706.ykstakip.data.repository.SqlExamRepository
                    .getInstance(context).getAllExams().first()
            }
            val learningRepository = LearningRepository.getInstance(context)
            val learningOutcomesBefore = learningRepository.outcomes()
            val learningQuestionsBefore = learningRepository.questions()
            val photosDir = java.io.File(context.filesDir, "review_photos")
            val photosBefore = photosDir.walkTopDown().filter { it.isFile }
                .associate { it.relativeTo(photosDir).path to it.readBytes().toList() }

            val error = org.junit.Assert.assertThrows(java.io.IOException::class.java) {
                FullBackupManager.merge(context, prepared)
            }
            assertTrue(error.message.orEmpty().contains("oturumu"))

            val preferencesAfter = preferenceNames.associateWith { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()
            }
            assertEquals(preferencesBefore, preferencesAfter)
            assertEquals(studyDaysBefore, StudyRepository(context).getAll())
            val examsAfter = kotlinx.coroutines.runBlocking {
                com.deniz0706.ykstakip.data.repository.SqlExamRepository
                    .getInstance(context).getAllExams().first()
            }
            assertEquals(examsBefore, examsAfter)
            assertEquals(learningOutcomesBefore, learningRepository.outcomes())
            assertEquals(learningQuestionsBefore, learningRepository.questions())
            val photosAfter = photosDir.walkTopDown().filter { it.isFile }
                .associate { it.relativeTo(photosDir).path to it.readBytes().toList() }
            assertEquals(photosBefore, photosAfter)
            assertEquals("[{\"id\":\"destination-session\"}]", productivityPrefs.getString("sessions", null))
            assertEquals("[\"destination-session\"]", productivityPrefs.getString("applied_session_ids", null))
        } finally {
            archive.delete()
            learningArchive.delete()
        }
    }

    @Test
    fun fullZipPrepareRejectsPendingExamSaveWithoutChangingDestination() {
        assertFullZipPrepareRejectionWithoutWrites {
            examPrefs.edit().putString("pending_exam_save_v1", "pending-exam").commit()
        }
    }

    @Test
    fun fullZipPrepareRejectsActiveFocusSegmentWithoutChangingDestination() {
        assertFullZipPrepareRejectionWithoutWrites {
            focusPrefs.edit()
                .putString("segment_id", "active-segment")
                .putString("segment_date", "2026-12-24")
                .putLong("started_at", 1234L)
                .commit()
        }
    }

    @Test
    fun fullZipPrepareRejectsEveryPendingFocusOperationKeyWithoutChangingDestination() {
        val pendingKeys = listOf(
            "save_operation_id",
            "save_operation_date",
            "save_operation_carry_date",
            "save_operation_carry_ms",
            "pending_productivity_segment_id",
            "pending_productivity_started_at",
            "pending_productivity_duration",
            "pending_productivity_questions",
            "segment_id",
            "segment_date",
            "questions_at_start"
        )
        pendingKeys.forEach { key ->
            assertFullZipPrepareRejectionWithoutWrites {
                focusPrefs.edit().putString(key, "pending-value").commit()
            }
            focusPrefs.edit().clear().commit()
        }

        listOf("started_at", "accumulated").forEach { key ->
            assertFullZipPrepareRejectionWithoutWrites {
                focusPrefs.edit().putLong(key, 1L).commit()
            }
            focusPrefs.edit().clear().commit()
        }
    }

    private fun assertFullZipPrepareRejectionWithoutWrites(configurePending: () -> Unit) {
        val archive = createMinimalFullBackupV3Archive()
        try {
            configurePending()
            val preferenceNames = (
                listOf(
                    "yks_takip_prefs", "yks_takip_study", "yks_takip_study_plan",
                    "yks_focus_session", "yks_exam_session_v1",
                    "ai_coach_long_term_memory", "yks_learning_journal"
                ) + FeaturePrefsBackupManager.PREFERENCE_FILES
            ).distinct()
            val preferencesBefore = preferenceNames.associateWith { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()
            }
            val studyDaysBefore = StudyRepository(context).getAll()
            val examsBefore = kotlinx.coroutines.runBlocking {
                com.deniz0706.ykstakip.data.repository.SqlExamRepository
                    .getInstance(context).getAllExams().first()
            }
            val photosDir = java.io.File(context.filesDir, "review_photos")
            val photosBefore = photosDir.walkTopDown().filter { it.isFile }
                .associate { it.relativeTo(photosDir).path to it.readBytes().toList() }

            val error = assertThrows(IOException::class.java) {
                FullBackupManager.prepareImport(context, android.net.Uri.fromFile(archive))
            }
            assertTrue(error.message.orEmpty().contains("oturumu"))

            val preferencesAfter = preferenceNames.associateWith { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()
            }
            assertEquals(preferencesBefore, preferencesAfter)
            assertEquals(studyDaysBefore, StudyRepository(context).getAll())
            val examsAfter = kotlinx.coroutines.runBlocking {
                com.deniz0706.ykstakip.data.repository.SqlExamRepository
                    .getInstance(context).getAllExams().first()
            }
            assertEquals(examsBefore, examsAfter)
            val photosAfter = photosDir.walkTopDown().filter { it.isFile }
                .associate { it.relativeTo(photosDir).path to it.readBytes().toList() }
            assertEquals(photosBefore, photosAfter)
        } finally {
            archive.delete()
        }
    }

    private fun createMinimalFullBackupV3Archive(): java.io.File {
        val archive = java.io.File(
            context.cacheDir,
            "restore-preflight-${java.util.UUID.randomUUID()}.zip"
        )
        val learningArchive = java.io.File(
            context.cacheDir,
            "restore-learning-${java.util.UUID.randomUUID()}.zip"
        )
        try {
            java.util.zip.ZipOutputStream(learningArchive.outputStream()).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("learning.json"))
                zip.write(
                    """{"format":"yks-learning-archive","version":1,"outcomes":[],"questions":[]}"""
                        .toByteArray(Charsets.UTF_8)
                )
                zip.closeEntry()
            }
            val manifest = org.json.JSONObject().apply {
                put("schema", "yks_takip_full_backup")
                put("version", 3)
                put("examCount", 0)
                put("studyDayCount", 0)
                put("learningOutcomeCount", 0)
                put("learningQuestionCount", 0)
                put("photoCount", 0)
            }.toString()
            java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
                fun entry(name: String, value: String) {
                    zip.putNextEntry(java.util.zip.ZipEntry(name))
                    zip.write(value.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                entry("manifest.json", manifest)
                entry("exams.json", "[]")
                entry("study.json", StudyBackupManager.exportJson(emptyList()))
                entry("focus_session.json", FocusSessionBackupManager.exportJson(context))
                entry("exam_session.json", ExamSessionBackupManager.exportJson(context))
                entry("feature_data.json", FeaturePrefsBackupManager.exportJson(context))
                zip.putNextEntry(java.util.zip.ZipEntry("learning.zip"))
                zip.write(learningArchive.readBytes())
                zip.closeEntry()
            }
            return archive
        } catch (e: Exception) {
            archive.delete()
            throw e
        } finally {
            learningArchive.delete()
        }
    }

}
