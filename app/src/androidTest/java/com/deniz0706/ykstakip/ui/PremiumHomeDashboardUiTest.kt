package com.deniz0706.ykstakip.ui

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.ui.home.PremiumHomeDashboard
import com.deniz0706.ykstakip.ui.theme.YksTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PremiumHomeDashboardUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun home_dashboard_shows_summary_without_repeating_statistics_or_navigation_actions() {
        composeRule.setContent {
            YksTheme {
                PremiumHomeDashboard(
                    exams = emptyList(),
                    onOpenLearning = { _, _ -> },
                    todayQuestions = 5,
                    dailyGoal = 10
                )
            }
        }

        composeRule.onNodeWithText("Ana Sayfa").assertExists()
        composeRule.onNodeWithText("Hazırlık durumun ve net gelişimin").assertExists()
        composeRule.onNodeWithText("Bugün").assertExists()
        composeRule.onNodeWithText("5/10").assertExists()
        composeRule.onNodeWithText("soru").assertExists()
        composeRule.onNodeWithText("Ortalama").assertExists()
        composeRule.onNodeWithText("Rekor").assertExists()
        composeRule.onNodeWithText("İlk denemeni ekle").assertExists()
        composeRule.onNodeWithText("AI Koç ile konuş").assertDoesNotExist()
        composeRule.onNodeWithText("+ Yeni Deneme").assertDoesNotExist()
    }

    @Test
    fun home_dashboard_keeps_latest_net_and_exam_type_selection() {
        val exams = listOf(
            Exam(id = 1, title = "TYT Deneme 1", date = "2026-11-20", type = ExamType.TYT),
            Exam(id = 2, title = "TYT Deneme 2", date = "2026-11-27", type = ExamType.TYT)
        )
        composeRule.setContent {
            YksTheme {
                PremiumHomeDashboard(
                    exams = exams,
                    onOpenLearning = { _, _ -> },
                    todayQuestions = 0,
                    dailyGoal = null,
                    targetTyt = 115f
                )
            }
        }

        composeRule.onNodeWithText("TYT").assertExists()
        composeRule.onNodeWithText("AYT").assertExists()
        composeRule.onNodeWithText("TYT Net Özeti").assertExists()
        composeRule.onNodeWithText("SEÇİLEN DENEME · 2/2").assertExists()
        composeRule.onNodeWithText("↻ Oynat").assertExists()
    }

    @Test
    fun home_dashboard_review_alert_opens_learning_hub() {
        var learningOpened = false
        composeRule.setContent {
            YksTheme {
                PremiumHomeDashboard(
                    exams = emptyList(),
                    onOpenLearning = { _, _ -> learningOpened = true },
                    reviewAlertCount = 2,
                    learningDoneCount = 3,
                    learningTotalCount = 8
                )
            }
        }

        composeRule.onNodeWithText("Tekrar önerileri (2)").performScrollTo().performClick()
        assert(learningOpened)
    }
}
