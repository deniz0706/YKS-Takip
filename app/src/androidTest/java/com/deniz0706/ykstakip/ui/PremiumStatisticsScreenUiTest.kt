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
    fun recent_trend_filter_shows_only_selected_exam_type() {
        val exams = listOf(
            Exam(id = 1, title = "TYT Deneme 1", date = "2026-11-18", type = ExamType.TYT,
                subjects = listOf(SubjectResult("Türkçe", 30, 5, 5, 40))),
            Exam(id = 2, title = "TYT Deneme 2", date = "2026-11-20", type = ExamType.TYT,
                subjects = listOf(SubjectResult("Türkçe", 32, 4, 4, 42))),
            Exam(id = 3, title = "AYT Deneme 1", date = "2026-11-21", type = ExamType.AYT),
            Exam(id = 4, title = "AYT Deneme 2", date = "2026-11-22", type = ExamType.AYT)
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

        composeRule.onNodeWithText("Toplam Deneme").assertExists()
        composeRule.onNodeWithText("Branş İstatistikleri · TYT").performScrollTo().assertExists()
        composeRule.onNodeWithText("Genel").assertExists()
        composeRule.onNodeWithText("Türkçe").assertExists()
        composeRule.onNodeWithText("Türkçe").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Dk / soru").onFirst().assertExists()
        composeRule.onAllNodesWithText("Yanlış").onFirst().performClick()
        composeRule.onNodeWithText("Genel Ortalama").assertDoesNotExist()
        composeRule.onNodeWithText("DENEME DÜELLOSU").performScrollTo().assertExists()
        composeRule.onNodeWithText("İki denemeyi karşılaştır").assertExists()
        composeRule.onNodeWithText("Son Denemeler").performScrollTo()
        composeRule.onNodeWithText("Net gelişimi").assertExists()
        composeRule.onNodeWithText("AYT").performClick()

        composeRule.onNodeWithText("AYT Deneme 1").assertExists()
        composeRule.onNodeWithText("TYT Deneme 1").assertDoesNotExist()
        composeRule.onNodeWithText("Net gelişimi").assertExists()
    }
}
