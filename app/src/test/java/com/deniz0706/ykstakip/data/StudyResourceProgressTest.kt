package com.deniz0706.ykstakip.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyResourceProgressTest {
    @Test
    fun combinesCompletedPagesAndTestsIntoOneProgressValue() {
        val resource = StudyResource(
            id = 1L, title = "Apotemi", totalPages = 200, completedPages = 100,
            totalTests = 40, completedTests = 20
        )
        assertEquals(0.5f, resource.progress, 0.0001f)
    }

    @Test
    fun pageAndTestDimensionsHaveEqualWeightAndSeparateProgress() {
        val resource = StudyResource(
            id = 3L, title = "Deneme kitabı", totalPages = 200, completedPages = 200,
            totalTests = 100, completedTests = 0
        )
        assertEquals(1f, resource.pageProgress, 0.0001f)
        assertEquals(0f, resource.testProgress, 0.0001f)
        assertEquals(0.5f, resource.progress, 0.0001f)
    }

    @Test
    fun singleTrackedDimensionUsesItsOwnProgress() {
        val resource = StudyResource(
            id = 4L, title = "Soru bankası", totalPages = 0, completedPages = 0,
            totalTests = 20, completedTests = 5
        )
        assertEquals(0.25f, resource.progress, 0.0001f)
    }

    @Test
    fun emptyResourceHasZeroProgressAndValuesAreClamped() {
        val empty = StudyResource(1L, "Kaynak", 0, 0, 0, 0)
        val over = StudyResource(2L, "Kaynak", 10, 50, 4, 8)
        assertEquals(0f, empty.progress, 0.0001f)
        assertEquals(1f, over.progress, 0.0001f)
    }
}
