package com.kylecorry.trail_sense.shared.dem.colors

import android.graphics.Color
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.trail_sense.shared.colors.AppColor

class WhiteToRedSlopeColorMap : SlopeColorMap by SampledSlopeColorMap(
    mapOf(
        5f to Color.WHITE,
        10f to AppColor.Yellow.color,
        20f to AppColor.Orange.color,
        30f to AppColor.Red.color,
        45f to Colors.interpolate(AppColor.Red.color, Color.BLACK, 0.5f)
    )
)
