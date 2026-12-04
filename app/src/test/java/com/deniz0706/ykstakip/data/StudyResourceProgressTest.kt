package com.deniz0706.ykstakip.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyResourceProgressTest {
    @Test
    fun progressIsBasedOnlyOnCompletedPages() {
        val resource = StudyResource(
            id = 1L, title = "Apotemi", totalPages = 200, completedPages = 100,
            totalTests = 40, completedTests = 40
        )
        assertEquals(0.5f, resource.progress, 0.0001f)
        assertEquals(0.5f, resource.pageProgress, 0.0001f)
    }

    @Test
    fun legacyTestValuesDoNotChangePageProgress() {
        val withoutTests = StudyResource(2L, "Kaynak", 120, 30, 0, 0)
        val withLegacyTests = StudyResource(3L, "Kaynak", 120, 30, 100, 100)
        assertEquals(withoutTests.progress, withLegacyTests.progress, 0.0001f)
    }

    @Test
    fun emptyResourceHasZeroProgressAndPageValuesAreClamped() {
        val empty = StudyResource(4L, "Kaynak", 0, 0, 0, 0)
        val over = StudyResource(5L, "Kaynak", 10, 50, 4, 4)
        assertEquals(0f, empty.progress, 0.0001f)
        assertEquals(1f, over.progress, 0.0001f)
    }
}
