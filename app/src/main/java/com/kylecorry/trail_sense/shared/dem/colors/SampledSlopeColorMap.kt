package com.kylecorry.trail_sense.shared.dem.colors

import com.kylecorry.andromeda.core.ui.colormaps.SampledColorMap

class SampledSlopeColorMap(colorsByDegrees: Map<Float, Int>) : SlopeColorMap {

    private val maxDegrees = colorsByDegrees.keys.max()

    private val map = SampledColorMap(colorsByDegrees.mapKeys { it.key / maxDegrees })

    override fun getSlopeColor(degrees: Float): Int {
        return map.getColor((degrees / maxDegrees).coerceIn(0f, 1f))
    }
}
