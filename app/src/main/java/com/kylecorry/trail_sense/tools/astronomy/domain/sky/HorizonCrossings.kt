package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.time.Time.middle
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import java.time.Duration
import java.time.Instant

data class HorizonCrossing(val time: Instant, val transition: AstronomyTransition)

/**
 * @param crossings the rises and sets in order
 */
class HorizonCrossings(
    start: Instant,
    end: Instant,
    val crossings: List<HorizonCrossing>,
    isUpAtStart: Boolean
) {

    val periodsUp: List<Range<Instant>> = buildList {
        var rise = start.takeIf { isUpAtStart }
        for (crossing in crossings) {
            if (crossing.transition == AstronomyTransition.Rise) {
                rise = crossing.time
            } else {
                rise?.let { add(Range(it, crossing.time)) }
                rise = null
            }
        }
        rise?.let { add(Range(it, end)) }
    }

    fun isUp(time: Instant): Boolean {
        return periodsUp.any { time in it }
    }

    fun getNext(time: Instant): HorizonCrossing? {
        return crossings.firstOrNull { it.time > time }
    }

    /**
     * @return the period with the closest middle to the time, or null if it is never up
     */
    fun getPeriodNear(time: Instant): Range<Instant>? {
        return periodsUp.minByOrNull { Duration.between(it.middle(), time).abs() }
    }
}
