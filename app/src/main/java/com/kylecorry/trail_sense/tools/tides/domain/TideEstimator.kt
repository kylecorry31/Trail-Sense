package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import java.time.Duration

sealed interface TideEstimator {
    val location: Coordinate?
    val isSemidiurnal: Boolean

    /**
     * @param location null to use the current location
     * @param isRelativeToMllw false for water levels relative to mean sea level
     */
    data class Model(
        override val location: Coordinate? = null,
        override val isSemidiurnal: Boolean = true,
        val isRelativeToMllw: Boolean = true
    ) : TideEstimator

    data class Clock(
        override val location: Coordinate? = null,
        override val isSemidiurnal: Boolean = true
    ) : TideEstimator

    data class LunitidalAutomatic(override val location: Coordinate? = null) : TideEstimator {
        override val isSemidiurnal = true
    }

    data class LunitidalLocal(
        val interval: Duration,
        override val location: Coordinate
    ) : TideEstimator {
        override val isSemidiurnal = true
    }

    data class LunitidalUtc(
        val interval: Duration,
        override val location: Coordinate? = null
    ) : TideEstimator {
        override val isSemidiurnal = true
    }
}
