package com.deniz0706.ykstakip.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductivityAnalyticsTest {
    @Test
    fun aggregatesStrongestWeekdayAndSixHourWindow() {
        val sessions = listOf(
            ProductivityLogRepository.Session("2026-11-30", 2, 9, 45),
            ProductivityLogRepository.Session("2026-11-30", 2, 10, 30),
            ProductivityLogRepository.Session("2026-11-29", 1, 19, 20),
            ProductivityLogRepository.Session("2026-11-28", 7, 13, 15)
        )
        val result = ProductivityAnalytics.summarize(sessions)
        assertEquals("Pazartesi", result.bestDayName)
        assertEquals("06.00–11.59", result.bestTimeRange)
        assertEquals(110, result.totalMinutes)
        assertEquals(4, result.sessionCount)
        assertEquals(0, result.totalQuestions)
    }

    @Test
    fun prefersSolvedQuestionCountsWhenFindingBestDayAndTime() {
        val sessions = listOf(
            ProductivityLogRepository.Session("2026-11-30", 2, 9, 20, 75),
            ProductivityLogRepository.Session("2026-11-29", 1, 19, 90, 12),
            ProductivityLogRepository.Session("2026-11-28", 7, 13, 30, 40)
        )
        val result = ProductivityAnalytics.summarize(sessions)
        assertEquals("Pazartesi", result.bestDayName)
        assertEquals("06.00–11.59", result.bestTimeRange)
        assertEquals(127, result.totalQuestions)
    }

    @Test
    fun returnsEmptySummaryWithoutRecordedFocusSessions() {
        val result = ProductivityAnalytics.summarize(emptyList())
        assertEquals(null, result.bestDayName)
        assertEquals(null, result.bestTimeRange)
        assertEquals(0, result.totalMinutes)
        assertEquals(0, result.sessionCount)
    }
}
