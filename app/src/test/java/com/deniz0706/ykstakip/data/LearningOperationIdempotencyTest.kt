package com.deniz0706.ykstakip.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LearningOperationIdempotencyTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        prefs = context.getSharedPreferences("yks_learning_journal", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    fun sameExamOperationIncrementsWrongCountOnlyOnce() {
        val repository = LearningRepository(context)
        val outcome = repository.outcomes().first()
        val initial = outcome.wrongCount

        assertTrue(repository.markWrong(outcome.id, "exam-save:stable"))
        assertTrue(LearningRepository(context).markWrong(outcome.id, "exam-save:stable"))

        assertEquals(initial + 1, LearningRepository(context).outcomes()
            .first { it.id == outcome.id }.wrongCount)
    }

    @Test
    fun malformedOutcomeJsonBlocksExamTriggeredWrite() {
        val original = "{corrupt-outcomes"
        prefs.edit().putString("outcomes", original).commit()
        val repository = LearningRepository(context)
        val outcomeId = repository.outcomes().first().id

        assertFalse(repository.markWrong(outcomeId, "exam-save:corrupt"))
        assertEquals(original, prefs.getString("outcomes", null))
    }
}
