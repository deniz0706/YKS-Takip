package com.deniz0706.ykstakip.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ClayMotionTest {
    @Test fun staggerGrowsPerItemAndIsCapped() {
        assertEquals(0L, ClayMotion.staggerDelayMs(0))
        assertEquals(110L, ClayMotion.staggerDelayMs(2))
        assertEquals(ClayMotion.MAX_STAGGER_STEPS * ClayMotion.STAGGER_MS, ClayMotion.staggerDelayMs(99))
    }

    @Test fun negativeIndexNeverDelaysBackwards() {
        assertEquals(0L, ClayMotion.staggerDelayMs(-3))
    }
}
