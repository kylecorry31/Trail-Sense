package com.kylecorry.trail_sense.tools.navigation.ui

import com.kylecorry.trail_sense.tools.paths.domain.PathDirection

sealed interface NavigationChoice {
    data object PickBeacon : NavigationChoice
    data object PickPath : NavigationChoice
    data object PickBearing : NavigationChoice
    data class Beacon(val beacon: com.kylecorry.trail_sense.tools.beacons.domain.Beacon) : NavigationChoice
    data class Path(
        val path: com.kylecorry.trail_sense.tools.paths.domain.Path,
        val direction: PathDirection?
    ) : NavigationChoice

    data class OpenTool(val toolId: Long) : NavigationChoice
}
