package com.deniz0706.ykstakip.util

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class XpRulesTest {
    @Test fun dailyQuestMilestonesAreCumulative() {
        assertEquals(0, XpRules.dailyQuestXp(XpRules.DayActivity(49, 119)))
        assertEquals(50, XpRules.dailyQuestXp(XpRules.DayActivity(60, 130)))
        assertEquals(180, XpRules.dailyQuestXp(XpRules.DayActivity(150, 240)))
    }

    @Test fun taggedErrorAndReviewQuestsPayOnTheirOwn() {
        assertEquals(30, XpRules.dailyQuestXp(XpRules.DayActivity(taggedError = true)))
        assertEquals(0, XpRules.dailyQuestXp(XpRules.DayActivity(reviews = 4)))
        assertEquals(40, XpRules.dailyQuestXp(XpRules.DayActivity(reviews = 5)))
    }

    @Test fun allQuestsBonusNeedsEveryMilestone() {
        val almost = XpRules.DayActivity(160, 250, true, 4)
        assertFalse(XpRules.allDailyQuestsDone(almost))
        assertEquals(210, XpRules.dailyQuestXp(almost))
        val all = almost.copy(reviews = 5)
        assertTrue(XpRules.allDailyQuestsDone(all))
        assertEquals(300, XpRules.dailyQuestXp(all))
        assertEquals(XpRules.maxDailyQuestXp(), XpRules.dailyQuestXp(all))
    }

    @Test fun dayXpAddsBaseQuestsAndReviewLedger() {
        val day = XpRules.DayActivity(160, 250, true, 5)
        assertEquals(735, XpRules.dayXp(day, 25))
        assertEquals(490, XpRules.dayXp(XpRules.DayActivity(40, 370), 0))
    }

    @Test fun weeklyTierBoundariesAndProgress() {
        assertEquals("Bronz", XpRules.weeklyTier(-10).name)
        assertEquals("Bronz", XpRules.weeklyTier(2999).name)
        assertEquals("Gümüş", XpRules.weeklyTier(3000).name)
        assertEquals("Platin", XpRules.weeklyTier(8999).name)
        assertEquals("Elmas", XpRules.weeklyTier(9000).name)
        assertEquals("Efsane", XpRules.weeklyTier(50000).name)
        val mid = XpRules.weeklyTier(6000)
        assertEquals("Altın", mid.name)
        assertEquals(7000, mid.nextFloor)
        assertEquals(0.5f, mid.progress, 0.001f)
        val top = XpRules.weeklyTier(11000)
        assertNull(top.nextFloor)
        assertEquals(1f, top.progress, 0.001f)
    }

    @Test fun weeklyExamBonusIsPaidOncePerCalendarWeek() {
        val bonuses = XpRules.weeklyBonuses(
            emptyMap(),
            listOf(LocalDate.parse("2026-12-04"), LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-07")),
            null, 0
        )
        assertEquals(
            mapOf(
                LocalDate.parse("2026-12-02") to XpRules.WEEKLY_EXAM_XP,
                LocalDate.parse("2026-12-07") to XpRules.WEEKLY_EXAM_XP
            ), bonuses
        )
    }

    @Test fun weeklyRingsBonusLandsOnAchievementDate() {
        val activity = mapOf(
            LocalDate.parse("2026-11-30") to XpRules.DayActivity(30, 30),
            LocalDate.parse("2026-12-01") to XpRules.DayActivity(30, 30),
            LocalDate.parse("2026-12-02") to XpRules.DayActivity(10, 10),
            LocalDate.parse("2026-12-03") to XpRules.DayActivity(50, 50)
        )
        assertEquals(
            mapOf(LocalDate.parse("2026-12-02") to XpRules.WEEKLY_RINGS_XP),
            XpRules.weeklyBonuses(activity, emptyList(), 10, 10)
        )
    }

    @Test fun weeklyRingsWithoutGoalsNeverTrigger() {
        val activity = mapOf(LocalDate.parse("2026-12-01") to XpRules.DayActivity(999, 999))
        assertTrue(XpRules.weeklyBonuses(activity, emptyList(), null, 0).isEmpty())
    }

    @Test fun weeklyRingsWithOnlyMinutesGoalIgnoreQuestions() {
        val activity = mapOf(
            LocalDate.parse("2026-11-30") to XpRules.DayActivity(0, 30),
            LocalDate.parse("2026-12-01") to XpRules.DayActivity(0, 30),
            LocalDate.parse("2026-12-02") to XpRules.DayActivity(0, 10)
        )
        assertEquals(
            mapOf(LocalDate.parse("2026-12-02") to XpRules.WEEKLY_RINGS_XP),
            XpRules.weeklyBonuses(activity, emptyList(), null, 10)
        )
    }
}
