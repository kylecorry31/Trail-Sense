package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.oceanography.Tide
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test

/**
 * Removing tiny wobbles (a high and low moments apart with nearly equal height) from tide lists.
 * Generated: 0 to 10 alternating tides, minutes to hours apart, 0 to 0.2 m high.
 */
class SmallDoubleTideFilterPropertyTest {

    private val start = ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"))

    private fun anyTides() = anyValue {
        var time = start
        List(anyInt(0, 10).value) {
            time = time.plusMinutes(anyLong(1L, 400L).value)
            Tide(time, it % 2 == 0, anyInt(0, 20).value * 0.01f)
        }
    }

    // The definition of a wobble: less than 2 hours apart and less than 0.05 m different
    private fun isSlack(first: Tide, second: Tide): Boolean {
        return Duration.between(first.time, second.time) < Duration.ofHours(2) &&
                Arithmetic.isApproximatelyEqual(first.height!!, second.height!!, tolerance = 0.05f)
    }

    @Test
    fun `no pair of tides with slack water remains`() {
        checkThat(anyTides()).satisfies { tides ->
            SmallDoubleTideFilter.filter(tides).zipWithNext().none { (a, b) -> isSlack(a, b) }
        }
    }

    @Test
    fun `high and low tides still alternate`() {
        checkThat(anyTides()).satisfies { tides ->
            SmallDoubleTideFilter.filter(tides).zipWithNext().all { (a, b) -> a.isHigh != b.isHigh }
        }
    }
}
