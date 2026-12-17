package com.kylecorry.trail_sense.shared.dem.colors

import android.graphics.Color

class GrayscaleSlopeColorMap : SlopeColorMap by SampledSlopeColorMap(
    mapOf(
        5f to Color.rgb(20, 20, 20),
        10f to Color.rgb(127, 127, 127),
        45f to Color.WHITE
    )
)
