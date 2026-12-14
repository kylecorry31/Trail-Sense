package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.roundToLong

enum class TideMethod {
    TideModel,
    TideClock,
    LunitidalInterval
}

enum class LunitidalIntervalSource {
    Automatic,
    Local,
    Utc
}

enum class TideFormField {
    Interval,
    Location,
    TideTimes
}

data class TideFormEntry(val isHigh: Boolean, val time: ZonedDateTime?, val height: Distance?)

data class TideForm(
    val method: TideMethod = TideMethod.TideModel,
    val intervalSource: LunitidalIntervalSource = LunitidalIntervalSource.Automatic,
    val interval: Duration = Duration.ZERO,
    val name: String? = null,
    val location: Coordinate? = null,
    val isSemidiurnal: Boolean = true,
    val entries: List<TideFormEntry> = emptyList()
) {

    private val isLunitidal = method == TideMethod.LunitidalInterval

    val requiresInterval = isLunitidal && intervalSource != LunitidalIntervalSource.Automatic

    val requiresLocation = method == TideMethod.TideModel ||
            (isLunitidal && intervalSource == LunitidalIntervalSource.Local)

    val requiresHighTide = isLunitidal && intervalSource == LunitidalIntervalSource.Automatic

    val requiresTideTimes = method == TideMethod.TideClock || requiresHighTide

    val hasTideTimes = entries.any { it.time != null }

    /**
     * @param isModelSemidiurnal only used by the tide model, which does not ask for the frequency
     * @return when the tide of this entry is likely to be, going by the closest entry with a time above it, or null if
     * there is none
     */
    fun estimateTime(entry: TideFormEntry, isModelSemidiurnal: Boolean): ZonedDateTime? {
        val previous = entries.takeWhile { it !== entry }.lastOrNull { it.time != null } ?: return null
        val isTwiceDaily = when (method) {
            TideMethod.TideModel -> isModelSemidiurnal
            TideMethod.TideClock -> isSemidiurnal
            TideMethod.LunitidalInterval -> true
        }
        val frequency = if (isTwiceDaily) TideConstituent.M2.speed else TideConstituent.M2.speed / 2
        val halfCycles = if (previous.isHigh == entry.isHigh) 2 else 1
        val minutes = halfCycles * 180 / frequency * 60
        return previous.time?.plusMinutes(minutes.roundToLong())
    }

    fun getMissingFields(): List<TideFormField> {
        val hasRequiredTide = entries.any { it.time != null && (it.isHigh || !requiresHighTide) }
        return listOfNotNull(
            TideFormField.Interval.takeIf { requiresInterval && interval.isZero },
            TideFormField.Location.takeIf { requiresLocation && location == null },
            TideFormField.TideTimes.takeIf { requiresTideTimes && !hasRequiredTide }
        )
    }

    /**
     * @param isModelSemidiurnal only used by the tide model, which does not ask for the frequency
     * @throws IllegalArgumentException if a local lunitidal interval has no location
     */
    fun toTideSource(id: Long, isVisible: Boolean, isModelSemidiurnal: Boolean): TideSource {
        return TideSource(
            id,
            entries.mapNotNull { entry ->
                entry.time?.let { Tide(it, entry.isHigh, entry.height?.meters()?.value) }
            },
            name,
            isVisible,
            estimator = getEstimator(isModelSemidiurnal)
        )
    }

    private fun getEstimator(isModelSemidiurnal: Boolean): TideEstimator {
        return when (method) {
            TideMethod.TideModel -> TideEstimator.Model(location, isModelSemidiurnal)
            TideMethod.TideClock -> TideEstimator.Clock(location, isSemidiurnal)
            TideMethod.LunitidalInterval -> when (intervalSource) {
                LunitidalIntervalSource.Automatic -> TideEstimator.LunitidalAutomatic(location)
                LunitidalIntervalSource.Local -> TideEstimator.LunitidalLocal(interval, requireNotNull(location))
                LunitidalIntervalSource.Utc -> TideEstimator.LunitidalUtc(interval, location)
            }
        }
    }

    companion object {
        fun from(source: TideSource, heightUnits: DistanceUnits): TideForm {
            val estimator = source.estimator
            val method = when (estimator) {
                is TideEstimator.Model -> TideMethod.TideModel
                is TideEstimator.Clock -> TideMethod.TideClock
                is TideEstimator.LunitidalAutomatic,
                is TideEstimator.LunitidalLocal,
                is TideEstimator.LunitidalUtc -> TideMethod.LunitidalInterval
            }
            val (intervalSource, interval) = when (estimator) {
                is TideEstimator.LunitidalLocal -> LunitidalIntervalSource.Local to estimator.interval
                is TideEstimator.LunitidalUtc -> LunitidalIntervalSource.Utc to estimator.interval
                else -> LunitidalIntervalSource.Automatic to Duration.ZERO
            }
            return TideForm(
                method,
                intervalSource,
                interval,
                source.name,
                source.location,
                estimator.isSemidiurnal,
                source.tides.map { tide ->
                    val height = tide.height?.let { Distance.meters(it).convertTo(heightUnits) }
                    TideFormEntry(tide.isHigh, tide.time, height)
                }
            )
        }
    }
}
