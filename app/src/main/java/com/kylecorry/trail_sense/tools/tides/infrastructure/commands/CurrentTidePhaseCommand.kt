package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.andromeda.core.time.SystemZonedDateTimeProvider
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import java.time.Instant

class CurrentTidePhaseCommand(
    private val tideService: TideService,
    private val timeProvider: IZonedDateTimeProvider = SystemZonedDateTimeProvider()
) {

    suspend fun execute(source: TideSource, time: Instant? = null): Float? = onDefault {
        val now = time?.toZonedDateTime() ?: timeProvider.getTime()
        tideService.getPredictor(source).getPhase(now)
    }

}
