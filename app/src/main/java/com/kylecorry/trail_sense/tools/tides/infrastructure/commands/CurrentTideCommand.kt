package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.andromeda.core.time.SystemZonedDateTimeProvider
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.CurrentTideData

class CurrentTideCommand(
    private val tideService: TideService,
    private val timeProvider: IZonedDateTimeProvider = SystemZonedDateTimeProvider()
) {

    suspend fun execute(source: TideSource): CurrentTideData = onDefault {
        tideService.getPredictor(source).getCurrentTideData(timeProvider.getTime())
    }

}
