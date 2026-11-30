package com.deniz0706.ykstakip.data

import android.content.Context
import java.time.LocalDate

/** Offline XP ledger for successfully completed mistake-review cards. */
class ReviewXpRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("review_xp_ledger", Context.MODE_PRIVATE)

    @Synchronized
    fun awardSuccessfulReview(date: LocalDate = LocalDate.now()): Int {
        val key = date.toString()
        val updated = prefs.getInt(key, 0) + XP_PER_SUCCESSFUL_REVIEW
        prefs.edit().putInt(key, updated).apply()
        return updated
    }

    fun getAll(): Map<String, Int> = prefs.all.mapNotNull { (key, value) ->
        val points = value as? Int ?: return@mapNotNull null
        if (runCatching { LocalDate.parse(key) }.isSuccess && points > 0) key to points else null
    }.toMap()

    companion object {
        const val XP_PER_SUCCESSFUL_REVIEW = 5
    }
}
