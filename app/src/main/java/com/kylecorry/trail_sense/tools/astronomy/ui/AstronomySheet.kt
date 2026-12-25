package com.kylecorry.trail_sense.tools.astronomy.ui

import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent

sealed interface AstronomySheet {
    data object Sun : AstronomySheet
    data object Moon : AstronomySheet
    data class Event(val event: SkyEvent) : AstronomySheet
}
