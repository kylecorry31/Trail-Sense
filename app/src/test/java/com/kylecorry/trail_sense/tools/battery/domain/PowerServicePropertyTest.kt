package com.kylecorry.trail_sense.tools.battery.domain

import com.kylecorry.lynx.edgeFloat
import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.edgeLong
import com.kylecorry.lynx.forRandom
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

    private fun Random.duration() = Duration.ofMillis(edgeLong(0L..1_000_000_000L))

    // Readings can be in any order, and the device clocks reset on reboot
    private fun Random.reading() = BatteryReading(
        Instant.ofEpochMilli(edgeLong(0L..1_000_000_000L)),
        edgeFloat(0f, 100f),
        edgeFloat(0f, 5000f),
        nextBoolean(),
        orNull { duration() },
        orNull { duration() }
    )

    // Up to 20 unrelated readings, far messier than a real battery
    private fun Random.readings() = List(edgeInt(0..20)) { reading() }

    @Test
    fun `deep sleep is between zero and one hundred percent`() {
        forRandom(1000) { readings() }.holds { readings ->
            val sleep = service.getDeepSleep(readings)
            sleep == null || sleep.percent in 0f..100f
        }
    }

    @Test
    fun `charge rates are finite`() {
        forRandom(1000) { readings() to nextBoolean() }.holds { (readings, hasCapacity) ->
            service.getRates(readings, Duration.ZERO, hasCapacity).all { it.isFinite() }
        }
    }
}
