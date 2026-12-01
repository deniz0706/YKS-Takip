package com.deniz0706.ykstakip.data

import androidx.test.core.app.ApplicationProvider
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExamSessionBranchSummaryTest {
    @Test
    fun preview_contains_unique_correct_and_wrong_outcomes_for_active_branch_subject() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = ExamSessionRepository(context)
        repository.reset()
        repository.configure("BRANŞ", 60)

        val learning = LearningRepository(context)
        val pair = learning.outcomes().groupBy { it.subject }.values.first { it.size >= 2 }.take(2)
        val correct = pair[0]
        val wrong = pair[1]
        val scope = "${correct.examType}|${com.deniz0706.ykstakip.domain.model.AytField.SAYISAL.name}"
        repository.setWrongOutcomeScope(scope)
        val key = "$scope|${correct.subject}"
        repository.setCorrectOutcomeIds(key, setOf(correct.id, correct.id))
        repository.setWrongOutcomeIds(key, setOf(wrong.id, wrong.id))
        repository.setWrongOutcomeReason(key, wrong.id, "BILGI")
        repository.recordSplit(correct.subject)

        val summary = repository.previewBranchSummary()
        assertEquals(listOf(correct.id), summary.correct.map { it.id })
        assertEquals(listOf(wrong.id), summary.wrong.map { it.id })
        assertTrue(summary.correct.none { it.id == wrong.id })

        repository.reset()
    }
}
