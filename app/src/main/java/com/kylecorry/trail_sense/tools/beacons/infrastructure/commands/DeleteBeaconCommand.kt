package com.kylecorry.trail_sense.tools.beacons.infrastructure.commands

import android.content.Context
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class DeleteBeaconCommand(
    private val context: Context,
    private val scope: CoroutineScope,
    private val service: BeaconService,
    private val onDeleted: () -> Unit
) {

    fun execute(beacon: Beacon) {
        Alerts.dialog(
            context,
            context.getString(R.string.delete),
            getAppService<FormatService>().formatBeaconName(beacon)
        ) { cancelled ->
            if (!cancelled) {
                scope.launch {
                    onIO {
                        service.delete(beacon)
                    }
                    onMain {
                        onDeleted()
                    }
                }
            }
        }
    }

}
