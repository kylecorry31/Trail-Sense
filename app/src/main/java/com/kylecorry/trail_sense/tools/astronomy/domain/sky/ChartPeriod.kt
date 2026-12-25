package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.time.Time.rangeAround
import com.kylecorry.sol.time.Time.toInstantRange
import com.kylecorry.sol.time.Time.toZonedDateTime
import java.time.Duration
import java.time.Instant

object ChartPeriod {

    /**
     * @param centered whether to show the hours around now instead of the day, when they include the time
     */
    fun get(time: Instant, now: Instant, centered: Boolean): Range<Instant> {
        val aroundNow = now.rangeAround(Duration.ofDays(1))
        return if (centered && time in aroundNow) aroundNow else time.toZonedDateTime().toLocalDate().toInstantRange()
    }
}
