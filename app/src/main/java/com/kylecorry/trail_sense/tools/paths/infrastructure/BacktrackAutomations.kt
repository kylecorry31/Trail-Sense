package com.kylecorry.trail_sense.tools.paths.infrastructure

import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration

object BacktrackAutomations {
    val start = Automation(
        NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED,
        PathsToolRegistration.ACTION_START_BACKTRACK
    )

    val stop = Automation(
        NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED,
        PathsToolRegistration.ACTION_STOP_BACKTRACK
    )
}
