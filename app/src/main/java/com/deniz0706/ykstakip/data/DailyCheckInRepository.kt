package com.deniz0706.ykstakip.data

import android.content.Context

/**
 * Offline daily energy/focus check-ins. Stored by date so later productivity
 * analytics can correlate subjective readiness with question and study totals.
 */
class DailyCheckInRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("yks_daily_checkins", Context.MODE_PRIVATE)

    data class CheckIn(
        val date: String,
        val energy: Int?,
        val focus: Int?
    )

    fun get(date: String): CheckIn = CheckIn(
        date = date,
        energy = prefs.getInt(key(date, "energy"), -1).takeIf { it in 1..5 },
        focus = prefs.getInt(key(date, "focus"), -1).takeIf { it in 1..5 }
    )

    fun saveEnergy(date: String, score: Int) {
        require(score in 1..5)
        prefs.edit().putInt(key(date, "energy"), score).apply()
    }

    fun saveFocus(date: String, score: Int) {
        require(score in 1..5)
        prefs.edit().putInt(key(date, "focus"), score).apply()
    }

    fun recent(): List<CheckIn> = prefs.all.keys
        .mapNotNull { storedKey ->
            val split = storedKey.lastIndexOf(':')
            if (split <= 0) null else storedKey.substring(0, split)
        }
        .distinct()
        .sortedDescending()
        .map(::get)

    private fun key(date: String, metric: String) = "$date:$metric"
}
