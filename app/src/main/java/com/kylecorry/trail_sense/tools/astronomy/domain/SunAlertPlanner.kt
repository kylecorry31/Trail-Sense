package com.kylecorry.trail_sense.tools.astronomy.domain

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

class SunAlertPlanner(
    private val alertBefore: Duration,
    private val alertWindowAfter: Duration = Duration.ZERO
) {

    private val alertWindow = Duration.ofMinutes(20)

    fun plan(
        now: ZonedDateTime,
        lastAlertDate: LocalDate,
        getSunEvent: (LocalDate) -> ZonedDateTime?
    ): SunAlertPlan {
        // WHY: An event near midnight can leave a date without one, and yesterday's can still be in its window
        val upcoming = (-1L..3L)
            .mapNotNull { getSunEvent(now.toLocalDate().plusDays(it)) }
            .filterNot { now.isAfter(it.plus(alertWindowAfter)) }

        val next = upcoming.firstOrNull()
            ?: return SunAlertPlan(null, now.plusDays(1), "no upcoming event")

        val alertTime = next.minus(alertBefore)
        if (now.isBefore(alertTime.minus(alertWindow))) {
            return SunAlertPlan(null, alertTime, "before alert window for ${next.toInstant()}")
        }

        val nextRun = upcoming.drop(1)
            .map { it.minus(alertBefore) }
            .firstOrNull { it.isAfter(now) }
            ?: now.plusDays(1)

        return if (next.toLocalDate() == lastAlertDate) {
            SunAlertPlan(null, nextRun, "already alerted for ${next.toInstant()}")
        } else {
            SunAlertPlan(next, nextRun, "within alert window for ${next.toInstant()}")
        }
    }
}

data class SunAlertPlan(
    val eventToAlert: ZonedDateTime?,
    val nextRun: ZonedDateTime,
    val reason: String
)
