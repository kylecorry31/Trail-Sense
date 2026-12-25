package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.views.TimelineEvent
import com.kylecorry.trail_sense.shared.views.TimelineView
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky

object SkyTimeline {

    fun getBars(context: Context, sky: Sky, sunTimesMode: SunTimesMode): List<TimelineView.Bar> {
        return listOf(
            TimelineView.Bar(
                context.getColor(R.color.sky_timeline_sun),
                sky.getSunCrossings(sunTimesMode).periodsUp
            ),
            TimelineView.Bar(context.getColor(R.color.sky_timeline_moon), sky.moonCrossings.periodsUp)
        )
    }

    fun getEvents(sky: Sky): List<TimelineEvent> {
        return sky.events.map { TimelineEvent(it.peak.toInstant(), R.drawable.ic_astronomy) }
    }
}
