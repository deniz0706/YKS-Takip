package com.deniz0706.ykstakip.ui.statistics

import kotlin.math.roundToInt

/** Inverse of the chart's inset point spacing. Both endpoints are selectable. */
internal fun nearestRankIndex(x: Float, width: Float, inset: Float, count: Int): Int {
    if (count <= 1 || width <= 2 * inset) return 0
    val fraction = ((x - inset) / (width - 2 * inset)).coerceIn(0f, 1f)
    return (fraction * (count - 1)).roundToInt()
}
