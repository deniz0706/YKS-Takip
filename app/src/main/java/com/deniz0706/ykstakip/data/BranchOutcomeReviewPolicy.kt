package com.deniz0706.ykstakip.data

/** Review-list policy for mistakes recorded in branch sessions. */
internal object BranchOutcomeReviewPolicy {
    fun shouldAddToReview(reason: String, attentionErrorCount: Int): Boolean = when (reason) {
        "BILGI" -> true
        "DIKKAT" -> attentionErrorCount >= 2
        else -> false
    }
}
