package com.kylecorry.trail_sense.tools.tides.domain.waterlevel

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.oceanography.Oceanography
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.waterlevel.AboveMeanLowerLowWaterCalculator
import com.kylecorry.sol.science.oceanography.waterlevel.HarmonicWaterLevelCalculator
import com.kylecorry.sol.science.oceanography.waterlevel.IWaterLevelCalculator
import com.kylecorry.sol.science.oceanography.waterlevel.LunitidalWaterLevelCalculator
import com.kylecorry.sol.science.oceanography.waterlevel.TideClockWaterLevelCalculator
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.range.TideSourceRangeCalculator
import java.time.Duration

class TideWaterLevelCalculatorFactory {

    private class Estimate(
        val withoutTides: IWaterLevelCalculator?,
        val aroundTide: (Tide) -> IWaterLevelCalculator
    )

    /**
     * @param harmonics the tide model's harmonics near the source, only used by the tide model
     */
    fun create(source: TideSource, harmonics: List<TidalHarmonic> = emptyList()): IWaterLevelCalculator {
        val range = TideSourceRangeCalculator().getRange(source)
        val tides = source.tides.sortedBy { it.time }.map { populateHeight(it, range) }
        val clock = { tide: Tide -> getClockCalculator(tide, source.principalFrequency, range) }
        val estimate = when (val estimator = source.estimator) {
            is TideEstimator.Model -> getModelEstimate(estimator, harmonics, clock)
            is TideEstimator.Clock -> Estimate(null, clock)
            is TideEstimator.LunitidalAutomatic -> getAutomaticLunitidalEstimate(estimator, tides, range, clock)
            is TideEstimator.LunitidalLocal -> getLunitidalEstimate(estimator.interval, estimator.location, range)
            is TideEstimator.LunitidalUtc -> getLunitidalEstimate(estimator.interval, Coordinate.zero, range)
        }

        if (tides.isEmpty()) {
            return estimate.withoutTides ?: PiecewiseWaterLevelCalculator(emptyList())
        }

        return TideTimesWaterLevelCalculator(tides, range, source.principalFrequency, estimate.aroundTide)
    }

    private fun getModelEstimate(
        estimator: TideEstimator.Model,
        harmonics: List<TidalHarmonic>,
        fallback: (Tide) -> IWaterLevelCalculator
    ): Estimate {
        val calculator = when {
            harmonics.isEmpty() -> null
            estimator.isRelativeToMllw -> AboveMeanLowerLowWaterCalculator(harmonics)
            else -> HarmonicWaterLevelCalculator(harmonics)
        }
        return Estimate(calculator) { calculator ?: fallback(it) }
    }

    private fun getAutomaticLunitidalEstimate(
        estimator: TideEstimator.LunitidalAutomatic,
        tides: List<Tide>,
        range: Range<Float>,
        fallback: (Tide) -> IWaterLevelCalculator
    ): Estimate {
        val location = estimator.location ?: Coordinate.zero
        val (highTides, lowTides) = tides.partition { it.isHigh }
        val highInterval = if (highTides.isEmpty()) {
            null
        } else {
            Oceanography.getMeanLunitidalInterval(highTides.map { it.time }, location)
        }
        val calculator = highInterval?.let {
            val lowInterval = Oceanography.getMeanLunitidalInterval(lowTides.map { tide -> tide.time }, location)
            LunitidalWaterLevelCalculator(it, location, lowInterval, range)
        }
        return Estimate(null) { calculator ?: fallback(it) }
    }

    private fun getLunitidalEstimate(interval: Duration, location: Coordinate, range: Range<Float>): Estimate {
        val calculator = LunitidalWaterLevelCalculator(interval, location, null, range)
        return Estimate(calculator) { calculator }
    }

    private fun getClockCalculator(tide: Tide, frequency: Float, range: Range<Float>): IWaterLevelCalculator {
        val amplitude = (range.end - range.start) / 2
        val z0 = tide.height!! - (if (tide.isHigh) amplitude else -amplitude)
        return TideClockWaterLevelCalculator(tide, frequency, amplitude, z0)
    }

    private fun populateHeight(tide: Tide, range: Range<Float>): Tide {
        return tide.copy(height = tide.height ?: (if (tide.isHigh) range.end else range.start))
    }
}
