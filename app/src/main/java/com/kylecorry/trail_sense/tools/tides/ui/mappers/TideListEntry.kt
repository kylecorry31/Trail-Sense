package com.kylecorry.trail_sense.tools.tides.ui.mappers

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.tools.tides.domain.TideSource

/**
 * @param tide the tide, with a null height when its height is not known
 * @param isEstimated true when the user didn't enter this tide's time
 */
data class TideListEntry(val tide: Tide, val isEstimated: Boolean) {
    companion object {
        fun from(tides: List<Tide>, source: TideSource?): List<TideListEntry> {
            if (source?.usesHarmonics == true) {
                return tides.map { TideListEntry(it, isEstimated = true) }
            }

            return tides.map {
                val enteredTide = source?.tides?.firstOrNull { entered ->
                    entered.time.toInstant() == it.time.toInstant()
                }
                TideListEntry(it.copy(height = enteredTide?.height), isEstimated = enteredTide == null)
            }
        }
    }
}
