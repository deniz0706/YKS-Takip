package com.deniz0706.ykstakip.domain

/** Pure arithmetic for converting timer milliseconds into whole journal minutes. */
object FocusSessionSaveMath {
    data class Breakdown(val loggedMinutes: Int, val remainingMs: Long)

    fun split(sessionMs: Long, carriedMs: Long): Breakdown {
        val safeSession = sessionMs.coerceAtLeast(0L)
        val safeCarry = carriedMs.coerceIn(0L, 59_999L)
        val combined = safeSession.coerceAtMost(Long.MAX_VALUE - safeCarry) + safeCarry
        return Breakdown(
            loggedMinutes = (combined / 60_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            remainingMs = combined % 60_000L
        )
    }

    fun fitsDailyLimit(existingMinutes: Int, additionalMinutes: Int): Boolean =
        existingMinutes in 0..StudyTimeAddition.DAILY_LIMIT && additionalMinutes >= 0 &&
            additionalMinutes <= StudyTimeAddition.DAILY_LIMIT - existingMinutes
}
