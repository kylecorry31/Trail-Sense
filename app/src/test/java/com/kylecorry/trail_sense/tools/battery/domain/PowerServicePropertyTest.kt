package com.kylecorry.trail_sense.tools.battery.domain

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.lynx.orNull
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

/**
 * Battery estimates from recorded readings.
 * Generated: readings in any order with any charge, and clocks which may be missing or go backwards.
 */
class PowerServicePropertyTest {

    private val service = PowerService()

    private fun Random.duration() = Duration.ofMillis(edgeCaseLong(0L..1_000_000_000L))

    // Readings can be in any order, and the device clocks reset on reboot
    private fun Random.reading() = BatteryReading(
        Instant.ofEpochMilli(edgeCaseLong(0L..1_000_000_000L)),
        edgeCaseFloat(0f, 100f),
        edgeCaseFloat(0f, 5000f),
        nextBoolean(),
        orNull { duration() },
        orNull { duration() }
    )

    // Up to 20 unrelated readings, far messier than a real battery
    private fun Random.readings() = List(edgeCaseInt(0..20)) { reading() }

    @Test
    fun `deep sleep is between zero and one hundred percent`() {
        checkThat(everySample { readings() }).satisfies { readings ->
            val sleep = service.getDeepSleep(readings)
            sleep == null || sleep.percent in 0f..100f
        }
    }

    @Test
    fun `charge rates are finite`() {
        checkThat(everySample { readings() to nextBoolean() }).satisfies { (readings, hasCapacity) ->
            service.getRates(readings, Duration.ZERO, hasCapacity).all { it.isFinite() }
        }
    }
}
