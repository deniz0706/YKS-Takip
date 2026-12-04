package com.deniz0706.ykstakip.data

import android.content.Context
import java.time.LocalDate

/** Two offline streak-freeze credits per calendar month. A credit protects today only. */
class StreakFreezeRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yks_streak_freezes", Context.MODE_PRIVATE)

    fun frozenDates(): Set<LocalDate> = prefs.getStringSet(KEY_DATES, emptySet()).orEmpty()
        .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

    fun isFrozen(date: String): Boolean = date in prefs.getStringSet(KEY_DATES, emptySet()).orEmpty()

    fun remainingThisMonth(today: LocalDate = LocalDate.now()): Int {
        val used = prefs.getStringSet(KEY_DATES, emptySet()).orEmpty().count { it.startsWith(today.toString().take(7)) }
        return (MONTHLY_ALLOWANCE - used).coerceAtLeast(0)
    }

    fun freezeTodayIfEligible(
        hasTodayActivity: Boolean,
        hasYesterdayActivity: Boolean,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        val key = today.toString()
        if (isFrozen(key)) return true
        if (hasTodayActivity || !hasYesterdayActivity || remainingThisMonth(today) <= 0) return false
        val updated = prefs.getStringSet(KEY_DATES, emptySet()).orEmpty().toMutableSet().apply { add(key) }
        return prefs.edit().putStringSet(KEY_DATES, updated).commit()
    }

    companion object {
        private const val KEY_DATES = "frozen_dates"
        private const val MONTHLY_ALLOWANCE = 2
    }
}
