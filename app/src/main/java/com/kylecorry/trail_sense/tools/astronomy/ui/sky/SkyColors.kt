package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.graphics.Color
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.core.ui.colormaps.SampledColorMap

object SkyColors {

    @ColorInt
    val DAY = Color.rgb(38, 112, 184)

    @ColorInt
    val NIGHT = Color.rgb(10, 15, 28)

    private val topColorsByAltitude = SampledColorMap(
        mapOf(
            -18f to Color.rgb(4, 6, 12),
            -9f to Color.rgb(7, 13, 31),
            -4f to Color.rgb(18, 35, 74),
            1f to Color.rgb(35, 74, 128),
            8f to Color.rgb(42, 101, 166),
            25f to DAY
        )
    )

    private val horizonColorsByAltitude = SampledColorMap(
        mapOf(
            -18f to NIGHT,
            -9f to Color.rgb(28, 36, 64),
            -4f to Color.rgb(168, 96, 79),
            1f to Color.rgb(238, 154, 85),
            8f to Color.rgb(230, 207, 163),
            25f to Color.rgb(158, 205, 238)
        )
    )

    @ColorInt
    fun getTopColor(sunAltitude: Float): Int {
        return topColorsByAltitude.getColor(sunAltitude)
    }

    @ColorInt
    fun getHorizonColor(sunAltitude: Float): Int {
        return horizonColorsByAltitude.getColor(sunAltitude)
    }
}
