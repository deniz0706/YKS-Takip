package com.deniz0706.ykstakip.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RankTrendProjectorTest {
    @Test
    fun rejectsInsufficientOrNonFutureHistory() {
        val date = LocalDate.parse("2026-11-30")
        assertNull(RankTrendProjector.project(listOf(
            RankTrendPoint(date.minusDays(10), 1000),
            RankTrendPoint(date.minusDays(5), 900)
        ), date.plusDays(30)))
        assertNull(RankTrendProjector.project(listOf(
            RankTrendPoint(date.minusDays(10), 1000),
            RankTrendPoint(date.minusDays(5), 900),
            RankTrendPoint(date, 800)
        ), date))
    }

    @Test
    fun returnsOrderedRangeAndBoundsNoisyExtrapolation() {
        val start = LocalDate.parse("2026-10-01")
        val points = listOf(
            RankTrendPoint(start, 100_000),
            RankTrendPoint(start.plusDays(7), 90_000),
            RankTrendPoint(start.plusDays(14), 95_000),
            RankTrendPoint(start.plusDays(21), 80_000)
        )
        val forecast = RankTrendProjector.project(points, start.plusDays(90))
        assertNotNull(forecast)
        assertEquals(true, forecast!!.lower <= forecast.center)
        assertEquals(true, forecast.upper >= forecast.center)
        assertEquals(true, forecast.upper <= 160_000)
    }
}
