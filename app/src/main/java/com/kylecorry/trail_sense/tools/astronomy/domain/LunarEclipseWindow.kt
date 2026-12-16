package com.kylecorry.trail_sense.tools.astronomy.domain

import java.time.ZonedDateTime

/**
 * When a lunar eclipse happens, which is the same for every location that can see it.
 */
data class LunarEclipseWindow(
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    val obscuration: Float
)
