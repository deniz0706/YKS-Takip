package com.deniz0706.ykstakip.ui.statistics

import org.junit.Assert.assertEquals
import org.junit.Test

class RankChartSelectionTest {
    @Test fun selectsBothEndsInEitherDirection() {
        for (count in listOf(2, 3, 21)) {
            for (index in (0 until count).reversed() + (0 until count)) {
                val x = 12f + 200f * index / (count - 1)
                assertEquals(index, nearestRankIndex(x, 224f, 12f, count))
            }
        }
        assertEquals(0, nearestRankIndex(-1f, 224f, 12f, 3))
        assertEquals(2, nearestRankIndex(225f, 224f, 12f, 3))
        assertEquals(0, nearestRankIndex(12f, 24f, 12f, 1))
    }
}
