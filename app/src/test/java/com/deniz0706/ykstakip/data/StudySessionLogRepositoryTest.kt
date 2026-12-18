package com.deniz0706.ykstakip.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class StudySessionLogRepositoryTest {
    private lateinit var context: Context
    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("yks_subject_study_logs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    fun sameOperationIdDoesNotDuplicateSubjectSegments() {
        val repository = StudySessionLogRepository(context)
        val entry = StudySessionLogRepository.Entry("2026-12-17", "Matematik", "Limit", 240_000L)

        assertTrue(repository.addAll(listOf(entry), "exam-save:stable"))
        // A fresh repository instance simulates a process restart before retry.
        assertTrue(StudySessionLogRepository(context).addAll(listOf(entry), "exam-save:stable"))

        assertEquals(1, repository.recent().size)
        assertEquals(240_000L, repository.recent().single().durationMs)
    }

    @Test
    fun malformedHistoryBlocksWritesAndPreservesOriginalPayload() {
        prefs.edit().putString("entries", "[{broken-json").commit()
        val repository = StudySessionLogRepository(context)

        assertTrue(repository.recent().isEmpty())
        assertFalse(repository.addAll(
            listOf(StudySessionLogRepository.Entry("2026-12-17", "Fizik", "", 60_000L)),
            "exam-save:corrupt"
        ))
        assertEquals("[{broken-json", prefs.getString("entries", null))
    }

    @Test
    fun appendingOperationPreservesLegacyEntriesAndPaceTarget() {
        val legacy = """[{"date":"2026-12-16","subject":"Matematik","topic":"Türev","durationMs":300000}]"""
        prefs.edit().putString("entries", legacy).commit()
        val repository = StudySessionLogRepository(context)

        assertTrue(repository.addAll(
            listOf(StudySessionLogRepository.Entry("2026-12-17", "Fizik", "Atışlar", 125_000L)),
            "exam-save:new"
        ))

        assertEquals(2, repository.recent().size)
        assertEquals("Matematik", repository.recent().last().subject)
        assertEquals(3, repository.targetMinutes("Fizik"))
    }

    @Test
    fun malformedOperationLedgerBlocksWritesWithoutChangingEntries() {
        val original = """[{"date":"2026-12-16","subject":"Biyoloji","topic":"Sistemler","durationMs":60000}]"""
        prefs.edit().putString("entries", original).putString("applied_operations", "{broken").commit()
        val repository = StudySessionLogRepository(context)

        assertFalse(repository.addAll(
            listOf(StudySessionLogRepository.Entry("2026-12-17", "Kimya", "Organik", 90_000L)),
            "exam-save:ledger-corrupt"
        ))
        assertEquals(original, prefs.getString("entries", null))
        assertEquals("{broken", prefs.getString("applied_operations", null))
    }

    @Test
    fun emptyOperationIsRememberedAcrossRetries() {
        val repository = StudySessionLogRepository(context)
        assertTrue(repository.addAll(emptyList(), "exam-save:empty"))
        assertTrue(repository.addAll(
            listOf(StudySessionLogRepository.Entry("2026-12-17", "Kimya", "Organik", 90_000L)),
            "exam-save:empty"
        ))
        assertTrue(repository.recent().isEmpty())
    }
    @Test
    fun concurrentRetriesAcrossRepositoryInstancesAppendOneSegment() {
        val entry = StudySessionLogRepository.Entry("2026-12-17", "Matematik", "Limit", 240_000L)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val successes = AtomicInteger(0)
        val first = StudySessionLogRepository(context)
        val second = StudySessionLogRepository(context)

        val workers = listOf(first, second).map { repository ->
            Thread {
                ready.countDown()
                if (start.await(5, TimeUnit.SECONDS) &&
                    repository.addAll(listOf(entry), "exam-save:concurrent")) {
                    successes.incrementAndGet()
                }
            }.apply { start() }
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS))
        start.countDown()
        workers.forEach { it.join(5_000) }

        assertEquals(2, successes.get())
        assertEquals(1, first.recent().size)
    }

}
