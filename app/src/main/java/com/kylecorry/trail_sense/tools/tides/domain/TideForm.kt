package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.tools.tides.domain.waterlevel.TideEstimator
import java.time.Duration
import java.time.ZonedDateTime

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
     */
    fun toTideTable(id: Long, isVisible: Boolean, isModelSemidiurnal: Boolean): TideTable {
        return TideTable(
            id,
            entries.mapNotNull { entry ->
                entry.time?.let { Tide(it, entry.isHigh, entry.height?.meters()?.value) }
            },
            name,
            location,
            isSemidiurnal = when (method) {
                TideMethod.TideModel -> isModelSemidiurnal
                TideMethod.TideClock -> isSemidiurnal
                TideMethod.LunitidalInterval -> true
            },
            isVisible = isVisible,
            estimator = when (method) {
                TideMethod.TideModel -> TideEstimator.TideModel
                TideMethod.TideClock -> TideEstimator.Clock
                TideMethod.LunitidalInterval -> TideEstimator.LunitidalInterval
            },
            lunitidalInterval = interval.takeIf { requiresInterval },
            lunitidalIntervalIsUtc = isLunitidal && intervalSource == LunitidalIntervalSource.Utc
        )
    }

    companion object {
        fun from(table: TideTable, heightUnits: DistanceUnits): TideForm {
            // WHY: Diurnal lunitidal tides with tide times have always been calculated using the tide clock
            val method = when (table.estimator) {
                TideEstimator.TideModel -> TideMethod.TideModel
                TideEstimator.Clock -> TideMethod.TideClock
                TideEstimator.LunitidalInterval -> if (!table.isSemidiurnal && table.tides.isNotEmpty()) {
                    TideMethod.TideClock
                } else {
                    TideMethod.LunitidalInterval
                }
            }
            val intervalSource = when {
                table.lunitidalInterval == null -> LunitidalIntervalSource.Automatic
                table.lunitidalIntervalIsUtc -> LunitidalIntervalSource.Utc
                else -> LunitidalIntervalSource.Local
            }
            return TideForm(
                method,
                intervalSource,
                table.lunitidalInterval ?: Duration.ZERO,
                table.name,
                table.location,
                table.isSemidiurnal,
                table.tides.map { tide ->
                    val height = tide.height?.let { Distance.meters(it).convertTo(heightUnits) }
                    TideFormEntry(tide.isHigh, tide.time, height)
                }
            )
        }
    }
}
