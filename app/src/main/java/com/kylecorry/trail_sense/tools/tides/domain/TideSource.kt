package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.data.Identifiable

data class TideSource(
    override val id: Long,
    val tides: List<Tide>,
    val name: String? = null,
    val isVisible: Boolean = true,
    val isEditable: Boolean = true,
    val estimator: TideEstimator = TideEstimator.Clock()
) : Identifiable {

    val location: Coordinate?
        get() = estimator.location

    val principalFrequency: Float
        get() {
            return if (estimator.isSemidiurnal) {
                TideConstituent.M2.speed
            } else {
                TideConstituent.M2.speed / 2
            }
        }

    val isAutomaticNearbyTide: Boolean
        get() = estimator is TideEstimator.Model && location == null

    val usesHarmonics: Boolean
        get() = tides.isEmpty() && estimator is TideEstimator.Model

}
