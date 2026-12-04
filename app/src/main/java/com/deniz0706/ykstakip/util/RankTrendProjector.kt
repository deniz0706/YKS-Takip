package com.deniz0706.ykstakip.util

import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RankTrendPoint(val date: LocalDate, val rank: Int)

data class RankTrendForecast(
    val center: Int,
    val lower: Int,
    val upper: Int
)

/**
 * Log-linear rank trend with a conservative forecast clamp and a residual-based
 * uncertainty band. Lower rank numbers mean better placement.
 */
object RankTrendProjector {
    fun project(points: List<RankTrendPoint>, targetDate: LocalDate): RankTrendForecast? {
        val samples = points.distinctBy { it.date }.sortedBy { it.date }.takeLast(5)
        if (samples.size < 3 || samples.map { it.date }.distinct().size < 3) return null
        if (!targetDate.isAfter(samples.last().date)) return null

        val xs = samples.map { it.date.toEpochDay().toDouble() }
        val ys = samples.map { ln(it.rank.coerceIn(1, 2_300_000).toDouble()) }
        val meanX = xs.average()
        val meanY = ys.average()
        val denominator = xs.sumOf { (it - meanX) * (it - meanX) }
        if (denominator <= 0.0) return null
        val slope = xs.indices.sumOf { index ->
            (xs[index] - meanX) * (ys[index] - meanY)
        } / denominator
        val intercept = meanY - slope * meanX
        val raw = exp(intercept + slope * targetDate.toEpochDay().toDouble())
        val lastRank = samples.last().rank.coerceIn(1, 2_300_000).toDouble()
        // Avoid extrapolating a short noisy streak into an implausible order-of-magnitude jump.
        val center = raw.coerceIn(lastRank * 0.5, lastRank * 2.0)
            .roundToInt().coerceIn(1, 2_300_000)

        val residuals = xs.indices.map { index ->
            ys[index] - (intercept + slope * xs[index])
        }
        val rmse = sqrt(residuals.sumOf { it * it } / residuals.size)
        val horizonDays = (targetDate.toEpochDay() - samples.last().date.toEpochDay()).toDouble()
        val spread = exp((rmse * sqrt(1.0 + horizonDays / 30.0)).coerceIn(0.04, 0.35))
        val lower = (center / spread).roundToInt().coerceIn(1, center)
        val upper = (center * spread).roundToInt().coerceIn(center, 2_300_000)
        return RankTrendForecast(center, lower, upper)
    }
}
