package com.kylecorry.trail_sense.tools.tides.ui.mappers

import com.kylecorry.sol.science.oceanography.Tide

/**
 * @param tide the tide, with a null height when its height is not known
 * @param isEstimated true when the user didn't enter this tide's time
 */
data class TideListEntry(val tide: Tide, val isEstimated: Boolean)
