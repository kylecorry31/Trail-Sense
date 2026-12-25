package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.TideTimeline
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

sealed interface TidesScreen {
    data object Loading : TidesScreen

    data class NoTides(val source: TideSource) : TidesScreen

    data class Ready(val timeline: TideTimeline, val time: Instant, val isNow: Boolean) : TidesScreen {
        val level = timeline.getWaterLevel(time)
        val hasHeight = timeline.isHeightKnown(time)
        val nextTide: Tide? = timeline.getNextTide(time)

        /**
         * The time until the next tide, which matches the difference between the times when shown without seconds
         */
        val timeUntilNextTide: Duration? = nextTide?.let {
            Duration.between(
                time.truncatedTo(ChronoUnit.MINUTES),
                it.time.toInstant().truncatedTo(ChronoUnit.MINUTES)
            )
        }

        /**
         * @return true if the user moved the water by selecting a time or tide, and not the clock
         */
        fun isMovedByUser(previous: Ready): Boolean {
            val isClockTick = previous.isNow && isNow && previous.timeline.source == timeline.source
            return previous.level != level && !isClockTick
        }
    }

    companion object {
        private val HALF_DAY = Duration.ofHours(12)

        /**
         * @param timeline the most recently loaded tides, which can be for another source or date
         * @param previous stays on screen until the tides around the time are ready, so nothing flickers
         */
        fun from(
            source: TideSource?,
            timeline: TideTimeline?,
            time: Instant,
            isNow: Boolean,
            previous: TidesScreen
        ): TidesScreen {
            val isLoaded =
                timeline != null && timeline.source == source && timeline.covers(time - HALF_DAY, time + HALF_DAY)
            return when {
                isLoaded && timeline.hasPredictions -> Ready(timeline, time, isNow)
                isLoaded -> NoTides(timeline.source)
                previous is Ready && previous.timeline.source == source -> previous
                previous is NoTides && previous.source == source -> previous
                else -> Loading
            }
        }
    }
}
