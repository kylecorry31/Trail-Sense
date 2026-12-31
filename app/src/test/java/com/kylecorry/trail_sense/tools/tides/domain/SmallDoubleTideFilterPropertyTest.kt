package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.oceanography.Tide
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import org.junit.jupiter.api.Test

/**
 * Removing tiny wobbles (a high and low moments apart with nearly equal height) from tide lists.
 * Generated: 0 to 10 alternating tides, minutes to hours apart, 0 to 0.2 m high.
 */
class SmallDoubleTideFilterPropertyTest {

    private val start = ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"))

    private fun Random.tides(): List<Tide> {
        var time = start
        return List(edgeCaseInt(0..10)) {
            time = time.plusMinutes(edgeCaseLong(1L..400L))
            Tide(time, it % 2 == 0, edgeCaseInt(0..20) * 0.01f)
        }
    }

    // The definition of a wobble: less than 2 hours apart and less than 0.05 m different
    private fun isSlack(first: Tide, second: Tide): Boolean {
        return Duration.between(first.time, second.time) < Duration.ofHours(2) &&
                Arithmetic.isApproximatelyEqual(first.height!!, second.height!!, tolerance = 0.05f)
    }

    @Test
    fun `no pair of tides with slack water remains`() {
        checkThat(everySample { tides() }).satisfies { tides ->
            SmallDoubleTideFilter.filter(tides).zipWithNext().none { (a, b) -> isSlack(a, b) }
        }
    }

    @Test
    fun `high and low tides still alternate`() {
        checkThat(everySample { tides() }).satisfies { tides ->
            SmallDoubleTideFilter.filter(tides).zipWithNext().all { (a, b) -> a.isHigh != b.isHigh }
        }
    }
}
