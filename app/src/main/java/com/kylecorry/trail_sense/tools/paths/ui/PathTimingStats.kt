package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.sol.math.statistics.Statistics
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import java.time.Duration

object PathTimingStats {
    /**
     * @return the minutes between points, or null if there are fewer than two points with a time
     */
    fun getSummary(points: List<PathPoint>): String? {
        val readings = points
            .filter { it.time != null }
            .sortedBy { it.time }
            .zipWithNext { a, b -> Duration.between(a.time, b.time).seconds / 60f }

        if (readings.isEmpty()) {
            return null
        }

        val mean = Statistics.mean(readings).roundPlaces(2)
        val stdev = Statistics.stdev(readings, mean = mean).roundPlaces(2)
        val max = readings.maxOrNull()?.roundPlaces(2) ?: 0f
        val median = Statistics.median(readings).roundPlaces(2)
        val quantile75 = Statistics.quantile(readings, 0.75f).roundPlaces(2)
        val quantile90 = Statistics.quantile(readings, 0.9f).roundPlaces(2)
        return """
            Mean: $mean
            Stdev: $stdev
            Max: $max
            Median: $median
            75th: $quantile75
            90th: $quantile90
        """.trimIndent()
    }
}
