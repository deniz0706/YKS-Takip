package com.deniz0706.ykstakip.ui

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.ui.statistics.PremiumStatisticsScreen
import com.deniz0706.ykstakip.ui.theme.YksTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PremiumStatisticsScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun branch_exam_analytics_have_a_separate_statistics_card() {
        val exams = listOf(
            Exam(id = 1, title = "TYT Deneme 1", date = "2026-11-18", type = ExamType.TYT,
                subjects = listOf(SubjectResult("Türkçe", 30, 5, 5, 40))),
            Exam(id = 2, title = "TYT Matematik Branş", date = "2026-11-20", type = ExamType.TYT,
                subjects = listOf(SubjectResult("Matematik", 28, 4, 8, 35)),
                isBranchExam = true),
            Exam(id = 3, title = "AYT Deneme 1", date = "2026-11-21", type = ExamType.AYT,
                subjects = listOf(SubjectResult("Matematik", 30, 5, 5, 45)))
        )

        composeRule.setContent {
            YksTheme {
                PremiumStatisticsScreen(
                    exams = exams,
                    obp = 88.2,
                    targetTyt = 115f,
                    targetAyt = 80f
                )
            }
        }

        composeRule.onNodeWithText("Genel Deneme").performScrollTo().assertExists()
        composeRule.onNodeWithText("Branş").performClick()
        composeRule.onNodeWithText("Genel Deneme").assertDoesNotExist()
        composeRule.onNodeWithText("Branş denemeleri").performScrollTo().assertExists()
        composeRule.onNodeWithText("TYT · Matematik").performScrollTo().assertExists()
    }

}
