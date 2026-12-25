package com.kylecorry.trail_sense.tools.tides.domain

import java.time.Instant

data class DaylightPeriod(val start: Instant, val end: Instant, val isDay: Boolean)
