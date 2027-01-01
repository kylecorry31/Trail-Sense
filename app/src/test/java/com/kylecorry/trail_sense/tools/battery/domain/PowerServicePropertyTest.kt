package com.kylecorry.trail_sense.tools.battery.domain

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Test

/**
 * Battery estimates from recorded readings.
 * Generated: readings in any order with any charge, and clocks which may be missing or go backwards.
 */
class PowerServicePropertyTest {

    private val service = PowerService()

    private fun anyDuration() = anyValue { Duration.ofMillis(anyLong(0L, 1_000_000_000L).value) }

    // Readings can be in any order, and the device clocks reset on reboot
    private fun anyReading() = anyValue {
        BatteryReading(
            Instant.ofEpochMilli(anyLong(0L, 1_000_000_000L).value),
            anyFloat(0f, 100f).value,
            anyFloat(0f, 5000f).value,
            anyBoolean().value,
            anyOrNull(anyDuration()).value,
            anyOrNull(anyDuration()).value
        )
    }

    // Up to 20 unrelated readings, far messier than a real battery
    private fun anyReadings() = anyList(anyReading(), 0..20)

    @Test
    fun `deep sleep is between zero and one hundred percent`() {
        checkThat(anyReadings()).satisfies { readings ->
            val sleep = service.getDeepSleep(readings)
            sleep == null || sleep.percent in 0f..100f
        }
    }

    @Test
    fun `charge rates are finite`() {
        checkThat(anyPair(anyReadings(), anyBoolean())).satisfies { readings, hasCapacity ->
            service.getRates(readings, Duration.ZERO, hasCapacity).all { it.isFinite() }
        }
    }
}
