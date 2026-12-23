package com.kylecorry.trail_sense.tools.pedometer.infrastructure

import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.tools.pedometer.domain.AveragePaceTimeMode
import java.time.Duration

interface IPedometerPreferences {
    var isEnabled: Boolean
    val resetDaily: Boolean
    var stepLength: Distance
    var alertDistance: Distance?
    var distanceAlertMode: AlertMode
    var stepHistory: Duration
    val averagePaceTimeMode: AveragePaceTimeMode
}
