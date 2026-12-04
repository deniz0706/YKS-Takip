package com.deniz0706.ykstakip.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Pure XP rules shared by the Home XP card and daily quest card.
 * Quest bonuses are derived from saved activity, tagged errors, review ledger and exam dates.
 */
object XpRules {
    const val XP_PER_REVIEW = 5

    data class Milestone(val target: Int, val xp: Int)

    val QUESTION_MILESTONES = listOf(
        Milestone(50, 20),
        Milestone(100, 30),
        Milestone(150, 50)
    )
    val FOCUS_MILESTONES = listOf(
        Milestone(120, 30),
        Milestone(240, 50)
    )

    const val TAGGED_ERROR_XP = 30
    const val REVIEW_QUEST_TARGET = 5
    const val REVIEW_QUEST_XP = 40
    const val ALL_DAILY_BONUS_XP = 50
    const val WEEKLY_EXAM_XP = 100
    const val WEEKLY_RINGS_XP = 150

    data class DayActivity(
        val questions: Int = 0,
        val minutes: Int = 0,
        val taggedError: Boolean = false,
        val reviews: Int = 0
    )

    fun baseXp(activity: DayActivity): Int =
        activity.questions.coerceAtLeast(0) + activity.minutes.coerceAtLeast(0)

    private fun milestoneXp(value: Int, milestones: List<Milestone>): Int =
        milestones.filter { value >= it.target }.sumOf { it.xp }

    fun questionQuestXp(questions: Int): Int = milestoneXp(questions, QUESTION_MILESTONES)
    fun focusQuestXp(minutes: Int): Int = milestoneXp(minutes, FOCUS_MILESTONES)

    fun allDailyQuestsDone(activity: DayActivity): Boolean =
        activity.questions >= QUESTION_MILESTONES.last().target &&
            activity.minutes >= FOCUS_MILESTONES.last().target &&
            activity.taggedError &&
            activity.reviews >= REVIEW_QUEST_TARGET

    fun dailyQuestXp(activity: DayActivity): Int {
        var xp = questionQuestXp(activity.questions) + focusQuestXp(activity.minutes)
        if (activity.taggedError) xp += TAGGED_ERROR_XP
        if (activity.reviews >= REVIEW_QUEST_TARGET) xp += REVIEW_QUEST_XP
        if (allDailyQuestsDone(activity)) xp += ALL_DAILY_BONUS_XP
        return xp
    }

    fun maxDailyQuestXp(): Int =
        QUESTION_MILESTONES.sumOf { it.xp } +
            FOCUS_MILESTONES.sumOf { it.xp } +
            TAGGED_ERROR_XP + REVIEW_QUEST_XP + ALL_DAILY_BONUS_XP

    fun dayXp(activity: DayActivity, reviewXp: Int): Int =
        baseXp(activity) + dailyQuestXp(activity) + reviewXp.coerceAtLeast(0)

    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * Weekly rewards are attached to the date they are first achieved.
     * Missing/zero goals are ignored; no configured goals means no ring reward.
     */
    fun weeklyBonuses(
        activity: Map<LocalDate, DayActivity>,
        examDates: Collection<LocalDate>,
        dailyQuestionGoal: Int?,
        dailyStudyGoalMinutes: Int
    ): Map<LocalDate, Int> {
        val bonuses = HashMap<LocalDate, Int>()
        fun add(date: LocalDate, xp: Int) {
            bonuses[date] = (bonuses[date] ?: 0) + xp
        }

        for ((_, dates) in examDates.groupBy(::weekStart)) {
            dates.minOrNull()?.let { add(it, WEEKLY_EXAM_XP) }
        }

        val questionTarget = (dailyQuestionGoal ?: 0).coerceAtLeast(0) * 7
        val minuteTarget = dailyStudyGoalMinutes.coerceAtLeast(0) * 7
        if (questionTarget > 0 || minuteTarget > 0) {
            for ((_, dates) in activity.keys.groupBy(::weekStart)) {
                var questions = 0
                var minutes = 0
                for (date in dates.sorted()) {
                    val day = activity.getValue(date)
                    questions += day.questions.coerceAtLeast(0)
                    minutes += day.minutes.coerceAtLeast(0)
                    val questionsDone = questionTarget == 0 || questions >= questionTarget
                    val minutesDone = minuteTarget == 0 || minutes >= minuteTarget
                    if (questionsDone && minutesDone) {
                        add(date, WEEKLY_RINGS_XP)
                        break
                    }
                }
            }
        }
        return bonuses
    }

    data class Tier(val name: String, val floor: Int)
    data class TierStatus(
        val name: String,
        val floor: Int,
        val nextFloor: Int?,
        val progress: Float
    )

    val WEEKLY_TIERS = listOf(
        Tier("Bronz", 0),
        Tier("Gümüş", 3000),
        Tier("Altın", 5000),
        Tier("Platin", 7000),
        Tier("Elmas", 9000),
        Tier("Efsane", 11000)
    )

    fun weeklyTier(xp: Int): TierStatus {
        val value = xp.coerceAtLeast(0)
        val current = WEEKLY_TIERS.last { value >= it.floor }
        val next = WEEKLY_TIERS.firstOrNull { it.floor > value }
        val progress = if (next == null) 1f else
            ((value - current.floor).toFloat() / (next.floor - current.floor)).coerceIn(0f, 1f)
        return TierStatus(current.name, current.floor, next?.floor, progress)
    }
}
