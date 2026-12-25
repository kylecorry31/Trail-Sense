package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import java.time.Instant
import java.time.LocalDate

data class TideTableRow(val entry: TideListEntry, val isPast: Boolean, val isNext: Boolean)

data class TideTableDay(val date: LocalDate, val rows: List<TideTableRow>)

data class TideTableScreen(val days: List<TideTableDay>, val hasHeights: Boolean) {
    companion object {
        /**
         * @param days in time order
         * @param today the date of [now]
         */
        fun from(days: List<Pair<LocalDate, List<TideListEntry>>>, now: Instant, today: LocalDate): TideTableScreen {
            val tides = days.flatMap { it.second }
            // WHY: The first tide of a table that starts after today isn't the next one from now
            val includesNextTide = days.isNotEmpty() && days.first().first <= today
            val nextTide = tides.firstOrNull { it.tide.time.toInstant() > now }.takeIf { includesNextTide }
            return TideTableScreen(
                days.map { (date, entries) ->
                    TideTableDay(
                        date,
                        entries.map { TideTableRow(it, it.tide.time.toInstant() < now, isNext = it == nextTide) }
                    )
                },
                hasHeights = tides.any { it.tide.height != null }
            )
        }
    }
}
