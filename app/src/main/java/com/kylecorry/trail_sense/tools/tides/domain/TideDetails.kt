package com.kylecorry.trail_sense.tools.tides.domain

data class TideDetails(
    val source: TideSource,
    val now: CurrentTideData,
    val today: DailyTideData
)
