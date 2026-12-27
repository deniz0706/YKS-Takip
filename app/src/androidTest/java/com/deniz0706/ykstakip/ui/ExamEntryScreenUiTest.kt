package com.deniz0706.ykstakip.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.history.ExamEntryScreen
import com.deniz0706.ykstakip.ui.theme.YksTheme
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExamEntryScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun valid_tyt_exam_can_be_submitted() {
        val saved = AtomicReference<Exam?>(null)

        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(
                    onBack = {},
                    onSave = { exam, finished -> saved.set(exam); finished(true) }
                )
            }
        }

        composeRule.onNodeWithText("Deneme adı *").performTextInput("Deneme Kontrol")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            val exam = saved.get()
            assertNotNull(exam)
            assertEquals("Deneme Kontrol", exam!!.title)
            assertEquals(ExamType.TYT, exam.type)
            assertEquals(4, exam.subjects.size)
            assertEquals(120, exam.totalQuestions)
        }
    }

    @Test
    fun rapidDoubleTapSubmitsOnlyOnceWhileSaveIsPending() {
        val saveCalls = AtomicInteger(0)
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(
                    onBack = {},
                    onSave = { _, _ -> saveCalls.incrementAndGet() }
                )
            }
        }

        composeRule.onNodeWithText("Deneme adı *").performTextInput("Çift Tıklama")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().performTouchInput {
            click()
            click()
        }

        composeRule.runOnIdle {
            assertEquals(1, saveCalls.get())
        }
    }

    @Test
    fun failedSaveReenablesSubmissionForRetry() {
        val attempts = AtomicInteger(0)
        val firstExamId = AtomicReference<Long?>(null)
        val stableIdRetries = AtomicInteger(0)
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(
                    onBack = {},
                    onSave = { exam, finished ->
                        attempts.incrementAndGet()
                        firstExamId.compareAndSet(null, exam.id)
                        if (firstExamId.get() == exam.id) stableIdRetries.incrementAndGet()
                        finished(false)
                    }
                )
            }
        }

        composeRule.onNodeWithText("Deneme adı *").performTextInput("Tekrar Denemesi")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals(2, attempts.get())
            assertEquals(2, stableIdRetries.get())
        }
    }

    @Test
    fun composite_subject_can_be_split_into_child_subject_results() {
        val saved = AtomicReference<Exam?>(null)
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(onBack = {}, onSave = { exam, finished -> saved.set(exam); finished(true) })
            }
        }

        composeRule.onNodeWithText("Fen Bilimleri: alt derslere ayır").performClick()
        composeRule.onNodeWithText("Deneme adı *").performTextInput("Fen Detay")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            val exam = saved.get()
            assertNotNull(exam)
            assertEquals(6, exam!!.subjects.size)
            assertEquals(listOf("Fizik", "Kimya", "Biyoloji"), exam.subjects.takeLast(3).map { it.subject })
            assertEquals(120, exam.totalQuestions)
        }
    }

    @Test
    fun tyt_physics_branch_uses_seven_question_catalog_entry() {
        val saved = AtomicReference<Exam?>(null)
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(onBack = {}, onSave = { exam, finished -> saved.set(exam); finished(true) })
            }
        }

        composeRule.onNodeWithText("Branş denemesi").performClick()
        composeRule.onNodeWithText("Fizik").performClick()
        composeRule.onNodeWithText("Deneme adı *").performTextInput("TYT Fizik")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            val exam = saved.get()
            assertNotNull(exam)
            assertEquals(true, exam!!.isBranchExam)
            assertEquals(7, exam.totalQuestions)
            assertEquals("Fizik", exam.subjects.single().subject)
        }
    }

    @Test
    fun ayt_branch_time_is_capped_at_180_minutes() {
        val saved = AtomicReference<Exam?>(null)
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(onBack = {}, onSave = { exam, finished -> saved.set(exam); finished(true) }, initialType = ExamType.AYT)
            }
        }

        composeRule.onNodeWithText("Deneme adı *").performTextInput("AYT Süre Sınırı")
        composeRule.onAllNodesWithText("Süre (dakika, en fazla 180)")[0]
            .performTextInput("999")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            val exam = saved.get()
            assertNotNull(exam)
            assertEquals(180, exam!!.subjects.first().timeMinutes)
        }
    }

    @Test
    fun subject_net_updates_live_and_answer_values_are_bounded() {
        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(onBack = {}, onSave = { _, finished -> finished(true) })
            }
        }

        composeRule.onAllNodesWithText("Doğru")[0].performTextInput("99")
        composeRule.onAllNodesWithText("Yanlış")[0].performTextInput("8")

        // Each answer field is capped at the subject's 40-question limit; the combined total remains invalid until corrected.
        composeRule.onNodeWithText("Net: 38,00").assertExists()
    }

    @Test
    fun subject_time_input_is_capped_at_tyt_exam_limit() {
        val saved = AtomicReference<Exam?>(null)

        composeRule.setContent {
            YksTheme {
                ExamEntryScreen(
                    onBack = {},
                    onSave = { exam, finished -> saved.set(exam); finished(true) }
                )
            }
        }

        composeRule.onNodeWithText("Deneme adı *").performTextInput("Süre Sınırı")
        composeRule.onAllNodesWithText("Süre (dakika, en fazla 165)")[0]
            .performTextInput("999")
        composeRule.onNodeWithText("Denemeyi Kaydet").performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            val exam = saved.get()
            assertNotNull(exam)
            assertEquals(165, exam!!.subjects.first().timeMinutes)
        }
    }

}
