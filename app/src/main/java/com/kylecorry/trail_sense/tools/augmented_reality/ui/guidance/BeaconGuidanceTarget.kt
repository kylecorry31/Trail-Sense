package com.kylecorry.trail_sense.tools.augmented_reality.ui.guidance

import android.graphics.Color
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.augmented_reality.domain.position.GeographicARPoint
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon

data class BeaconGuidanceTarget(
    val beacon: Beacon
) : ARGuidanceTarget {
    override suspend fun refresh(request: ARGuidanceRefreshRequest): ARGuidanceTargetState {
        return ARGuidanceTargetState(
            ARGuidanceDisplayState(
                getAppService<FormatService>().formatBeaconName(beacon),
                beacon.icon?.icon ?: R.drawable.ic_location,
                iconTint = Colors.mostContrastingColor(Color.WHITE, Color.BLACK, beacon.color),
                iconBackgroundTint = beacon.color
            ),
            GeographicARPoint(beacon.coordinate, beacon.elevation)
        )
    }
}
