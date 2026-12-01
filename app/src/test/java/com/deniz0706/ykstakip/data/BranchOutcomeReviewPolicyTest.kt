package com.deniz0706.ykstakip.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchOutcomeReviewPolicyTest {
    @Test
    fun information_gap_is_added_immediately() {
        assertTrue(BranchOutcomeReviewPolicy.shouldAddToReview("BILGI", 0))
        assertTrue(BranchOutcomeReviewPolicy.shouldAddToReview("BILGI", 1))
    }

    @Test
    fun attention_error_is_added_after_second_occurrence() {
        assertFalse(BranchOutcomeReviewPolicy.shouldAddToReview("DIKKAT", 0))
        assertFalse(BranchOutcomeReviewPolicy.shouldAddToReview("DIKKAT", 1))
        assertTrue(BranchOutcomeReviewPolicy.shouldAddToReview("DIKKAT", 2))
        assertTrue(BranchOutcomeReviewPolicy.shouldAddToReview("DIKKAT", 3))
    }

    @Test
    fun unknown_reason_is_not_added() {
        assertFalse(BranchOutcomeReviewPolicy.shouldAddToReview("UNKNOWN", 10))
    }
}
