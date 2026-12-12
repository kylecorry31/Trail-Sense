package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.DailyTideData
import java.time.LocalDate

class DailyTideCommand(private val tideService: TideService) {

    suspend fun execute(source: TideSource, date: LocalDate): DailyTideData = onDefault {
        tideService.getPredictor(source).getDailyTideData(date)
    }

}
