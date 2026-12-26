package com.deniz0706.ykstakip.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FocusSessionSaveMathTest {
    @Test fun preservesSubMinuteCarryAndCapsInvalidInput() {
        assertEquals(FocusSessionSaveMath.Breakdown(1, 0), FocusSessionSaveMath.split(30_000, 30_000))
        assertEquals(FocusSessionSaveMath.Breakdown(0, 59_999), FocusSessionSaveMath.split(-1, 90_000))
        val extreme = FocusSessionSaveMath.split(Long.MAX_VALUE, 1)
        assertEquals(Int.MAX_VALUE, extreme.loggedMinutes)
        assertTrue(extreme.remainingMs in 0L..59_999L)
    }

    @Test fun dailyLimitIsInclusive() {
        assertTrue(FocusSessionSaveMath.fitsDailyLimit(1439, 1))
        assertFalse(FocusSessionSaveMath.fitsDailyLimit(1440, 1))
        assertFalse(FocusSessionSaveMath.fitsDailyLimit(10, Int.MAX_VALUE))
    }
}
