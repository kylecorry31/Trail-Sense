package com.kylecorry.trail_sense.shared.data

import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Reading
import java.time.Instant
import kotlin.math.abs
import org.junit.jupiter.api.Test

/** Smoothing sensor data sampled at irregular intervals, with and without variation. */
class DataUtilsPropertyTest {

    // Positive intervals avoid duplicate timestamps while allowing pauses of up to a minute.
    private fun anySeries() = anyValue {
        var seconds = 0
        List(anyInt(3, 40).value) {
            seconds += anyInt(1, 60).value
            Vector2(seconds.toFloat(), anyFloat(-100f, 100f).value)
        }
    }

    @Test
    fun `smoothing preserves every x coordinate in order`() {
        checkThat(anySeries()).satisfies { points ->
            val smoothed = DataUtils.smooth(points)
            smoothed.map { it.x } == points.map { it.x }
        }
    }

    @Test
    fun `temporal smoothing preserves every reading time in order`() {
        checkThat(anySeries()).satisfies { points ->
            val readings = points.map { Reading(it.y, Instant.ofEpochSecond(it.x.toLong())) }
            val smoothed = DataUtils.smoothTemporal(readings, 0.3f)
            smoothed.map { it.time } == readings.map { it.time }
        }
    }

    // Allow 0.001 for rounding in the local regression.
    @Test
    fun `smoothing a constant signal keeps it constant`() {
        checkThat(anySeries()).satisfies { points ->
            val level = points.first().y
            val constant = points.map { Vector2(it.x, level) }
            val smoothed = DataUtils.smooth(constant, 0.5f)
            smoothed.size == points.size && smoothed.all { abs(it.y - level) < 0.001f }
        }
    }
}
