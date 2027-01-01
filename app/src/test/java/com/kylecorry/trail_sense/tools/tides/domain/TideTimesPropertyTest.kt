package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.test_utils.anyPermutation
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test

/**
 * Predicting the water level between tides the user entered from a tide table.
 * Generated: 3 to 8 alternating high (1 to 10 m) and low (-5 to 0.5 m) tides.
 */
class TideTimesPropertyTest {

    private val zone = ZoneId.of("UTC")

    // Tides 5 to 7.5 hours apart, on any date from 2001 to 2033
    private fun anyTideTable() = anyValue {
        var time = ZonedDateTime.ofInstant(Instant.ofEpochSecond(anyLong(1_000_000_000L, 2_000_000_000L).value), zone)
        var isHigh = anyBoolean().value
        List(anyInt(3, 8).value) {
            val height = if (isHigh) anyFloat(1f, 10f).value else anyFloat(-5f, 0.5f).value
            val tide = Tide(time, isHigh, height)
            time = time.plusMinutes(anyLong(300L, 450L).value)
            isHigh = !isHigh
            tide
        }
    }

    private fun anyShuffledTideTable() = anyValue { anyPermutation(anyTideTable().value).value }

    private fun predictor(tides: List<Tide>) = TidePredictor(TideSource(0, tides))

    /** The water level at evenly spaced times from one tide to the next */
    private fun TidePredictor.levelsBetween(first: Tide, second: Tide): List<Float> {
        val step = Duration.between(first.time, second.time).dividedBy(12)
        return (0L..12L).map { getWaterLevel(first.time.plus(step.multipliedBy(it))) }
    }

    @Test
    fun `the water level at an entered tide is its height`() {
        checkThat(anyShuffledTideTable()).satisfies { tides ->
            val predictor = predictor(tides)
            tides.all { Arithmetic.isApproximatelyEqual(predictor.getWaterLevel(it.time), it.height!!, tolerance = 0.01f) }
        }
    }

    // The 1 mm allows for rounding
    @Test
    fun `the water only rises toward a high tide and falls toward a low tide`() {
        checkThat(anyTideTable()).satisfies { tides ->
            val predictor = predictor(tides)
            tides.zipWithNext().all { (first, second) ->
                val direction = if (second.isHigh) 1 else -1
                predictor.levelsBetween(first, second).zipWithNext().all { (a, b) -> (b - a) * direction >= -0.001f }
            }
        }
    }

    @Test
    fun `an entered tide is listed once on its day`() {
        checkThat(anyTideTable()).satisfies { tides ->
            val predictor = predictor(tides)
            // WHY: The first and last tides border estimates, which may not turn exactly at the entered time
            tides.drop(1).dropLast(1).all { tide ->
                predictor.getTides(tide.time.toLocalDate(), zone).count { it == tide } == 1
            }
        }
    }
}
