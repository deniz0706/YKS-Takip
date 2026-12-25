package com.deniz0706.ykstakip.data

import android.content.Context
import com.deniz0706.ykstakip.domain.model.QuestionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RemainingJsonPreferenceGuardsTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private fun prefs(name: String) =
        context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before
    fun clearStores() {
        listOf(
            "yks_study_resources",
            "yks_backup_targets",
            "yks_learning_journal"
        ).forEach { prefs(it).edit().clear().commit() }
    }

    @Test
    fun malformedStudyResourcesBlockAddAndDeleteWithoutReplacingRawJson() {
        val store = prefs("yks_study_resources")
        val original = "{corrupt-study-resources"
        store.edit().putString("items", original).commit()
        val repository = StudyResourceRepository(context)

        assertTrue(repository.getAll().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.save(StudyResource(1L, "Matematik", 100, 0, 0, 0))
        }
        assertThrows(IllegalStateException::class.java) {
            repository.delete(1L)
        }
        assertEquals(original, store.getString("items", null))
    }

    @Test
    fun validStudyResourceRecoveryReenablesWrites() {
        val store = prefs("yks_study_resources")
        val repository = StudyResourceRepository(context)
        store.edit().putString("items", "{corrupt-study-resources").commit()
        assertTrue(repository.getAll().isEmpty())
        store.edit().putString(
            "items",
            """[{"id":1,"title":"Fizik","totalPages":100,"completedPages":20,"totalTests":5,"completedTests":1}]"""
        ).commit()

        assertEquals("Fizik", repository.getAll().single().title)
        repository.save(StudyResource(2L, "Matematik", 200, 0, 0, 0))
        assertEquals(2, repository.getAll().size)
    }

    @Test
    fun malformedBackupTargetsBlockAddAndDeleteWithoutReplacingRawJson() {
        val store = prefs("yks_backup_targets")
        val original = "{corrupt-backup-targets"
        store.edit().putString("targets", original).commit()
        val repository = BackupTargetRepository(context)

        assertTrue(repository.getAll().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.save(BackupTarget(1L, "Bilgisayar", 10_000, "SAY"))
        }
        assertThrows(IllegalStateException::class.java) {
            repository.delete(1L)
        }
        assertEquals(original, store.getString("targets", null))
    }

    @Test
    fun malformedStudyResourceRowBlocksWritesAndPreservesCompleteArray() {
        val store = prefs("yks_study_resources")
        val original = """[{"id":1,"title":"Fizik","totalPages":100,"completedPages":20},{"id":2,"title":42,"totalPages":50,"completedPages":0}]"""
        store.edit().putString("items", original).commit()
        val repository = StudyResourceRepository(context)

        assertTrue(repository.getAll().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.save(StudyResource(3L, "Matematik", 200, 0, 0, 0))
        }
        assertEquals(original, store.getString("items", null))
    }

    @Test
    fun validBackupTargetRecoveryReenablesWrites() {
        val store = prefs("yks_backup_targets")
        val repository = BackupTargetRepository(context)
        store.edit().putString("targets", "{corrupt-backup-targets").commit()
        assertTrue(repository.getAll().isEmpty())
        store.edit().putString(
            "targets",
            """[{"id":1,"name":"Bilgisayar","targetRank":10000}]"""
        ).commit()

        assertEquals("Bilgisayar", repository.getAll().single().name)
        repository.save(BackupTarget(2L, "İTÜ", 5000, "SAY"))
        assertEquals(2, repository.getAll().size)
    }

    @Test
    fun malformedBackupTargetRowBlocksWritesAndPreservesCompleteArray() {
        val store = prefs("yks_backup_targets")
        val original = """[{"id":1,"name":"Bilgisayar","targetRank":10000,"mode":"SAY"},{"id":2,"name":"Hukuk","targetRank":"5000","mode":"EA"}]"""
        store.edit().putString("targets", original).commit()
        val repository = BackupTargetRepository(context)

        assertTrue(repository.getAll().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.save(BackupTarget(3L, "İTÜ", 5000, "SAY"))
        }
        assertEquals(original, store.getString("targets", null))
    }

    @Test
    fun malformedLearningOutcomeFieldTypesBlockWritesAndPreserveRawJson() {
        val store = prefs("yks_learning_journal")
        val original = """[{"id":"topic-1","examType":"TYT","subject":"Matematik","topic":"Sayılar","title":"Sayılar","wrongCount":"çok"}]"""
        store.edit().putString("outcomes", original).putString("questions", "[]").commit()
        val repository = LearningRepository(context)

        assertTrue(repository.outcomes().isNotEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.addOutcome("TYT", "Matematik", "Sayılar", "Yeni konu")
        }
        assertEquals(original, store.getString("outcomes", null))
        assertFalse(store.getBoolean("learning_topics_v1", false))
    }

    @Test
    fun unknownQuestionStatusBlocksWritesAndPreservesRawJson() {
        val store = prefs("yks_learning_journal")
        val original = """[{"id":"question-1","outcomeId":"topic-1","title":"Soru","status":"FUTURE_STATUS"}]"""
        store.edit().putString("outcomes", "[]").putString("questions", original).commit()
        val repository = LearningRepository(context)
        val outcomeId = repository.outcomes().first().id

        assertTrue(repository.questions().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.addQuestion(
                outcomeId = outcomeId,
                title = "Yeni soru",
                notes = "",
                status = QuestionStatus.GERI_DON
            )
        }
        assertEquals(original, store.getString("questions", null))
        assertFalse(store.getBoolean("learning_topics_v1", false))
    }

    @Test
    fun malformedLearningOutcomesBlockMutationsAndConstructorMigrations() {
        val store = prefs("yks_learning_journal")
        val original = "{corrupt-outcomes"
        store.edit().putString("outcomes", original).putString("questions", "[]").commit()
        val repository = LearningRepository(context)
        val seeded = repository.outcomes().first()

        assertThrows(IllegalStateException::class.java) {
            repository.addOutcome("TYT", "Matematik", "Sayılar", "Yeni konu")
        }
        assertThrows(IllegalStateException::class.java) {
            repository.updateOutcome(seeded.id) { it.copy(completed = true) }
        }
        assertFalse(repository.markWrong(seeded.id, "corrupt-outcomes-operation"))
        assertThrows(IllegalStateException::class.java) {
            repository.markWrong(seeded.id)
        }
        repository.deleteCustomOutcome("non-existent-custom-id")

        assertEquals(original, store.getString("outcomes", null))
        assertFalse(store.getBoolean("learning_topics_v1", false))
        assertFalse(store.getBoolean("learning_meb_units_v1", false))
        assertFalse(store.getBoolean("learning_meb_units_v2", false))
        assertFalse(store.getBoolean("learning_kitapsec_v1", false))
        assertFalse(store.getBoolean("learning_science_ayt_separation_v1", false))
        assertFalse(store.getBoolean("learning_supplied_curriculum_v1", false))
        assertEquals(null, store.getString("before_kitapsec_outcomes_v1", null))
        assertEquals(null, store.getString("before_supplied_curriculum_outcomes_v1", null))
    }

    @Test
    fun verifiedLearningArchiveCanReplaceCorruptStoresAndReenableWrites() {
        val store = prefs("yks_learning_journal")
        val existingRepository = LearningRepository(context)
        store.edit()
            .putString("outcomes", "{corrupt-outcomes")
            .putString("questions", "{corrupt-questions")
            .commit()
        val restoringRepository = LearningRepository(context)
        val restored = LearningSeed.starter.take(1)

        assertTrue(restoringRepository.persistRestoredSnapshot(restored, emptyList()))
        assertTrue(store.getString("outcomes", null) != "{corrupt-outcomes")
        assertEquals("[]", store.getString("questions", null))
        existingRepository.addOutcome("TYT", "Matematik", "Sayılar", "Geri yükleme sonrası kayıt")

        assertTrue(existingRepository.outcomes().any { it.title == "Geri yükleme sonrası kayıt" })
    }

    @Test
    fun malformedLearningQuestionsBlockAddAndUpdateAndPreserveMigrationState() {
        val store = prefs("yks_learning_journal")
        val original = "{corrupt-questions"
        store.edit().putString("outcomes", "[]").putString("questions", original).commit()
        val repository = LearningRepository(context)
        val outcomeId = repository.outcomes().first().id

        assertTrue(repository.questions().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.addQuestion(
                outcomeId = outcomeId,
                title = "Tekrar bak",
                notes = "",
                status = QuestionStatus.GERI_DON
            )
        }
        assertThrows(IllegalStateException::class.java) {
            repository.updateQuestion("missing-question") { it.copy(title = "Değişti") }
        }
        repository.deleteQuestion("missing-question")

        assertEquals(original, store.getString("questions", null))
        assertFalse(store.getBoolean("learning_topics_v1", false))
        assertFalse(store.getBoolean("learning_meb_units_v1", false))
        assertFalse(store.getBoolean("learning_meb_units_v2", false))
        assertFalse(store.getBoolean("learning_kitapsec_v1", false))
        assertFalse(store.getBoolean("learning_science_ayt_separation_v1", false))
        assertFalse(store.getBoolean("learning_supplied_curriculum_v1", false))
        assertEquals(null, store.getString("before_kitapsec_questions_v1", null))
        assertEquals(null, store.getString("before_supplied_curriculum_questions_v1", null))
    }
}
